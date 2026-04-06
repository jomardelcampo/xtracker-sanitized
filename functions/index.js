const admin = require("firebase-admin");
const bs58Module = require("bs58");
const crypto = require("crypto");
const {onCall, HttpsError} = require("firebase-functions/v2/https");
const {setGlobalOptions} = require("firebase-functions/v2");
const {defineSecret, defineString} = require("firebase-functions/params");
const nacl = require("tweetnacl");

admin.initializeApp();
setGlobalOptions({maxInstances: 10, region: "us-central1"});

const db = admin.firestore();
const bs58 = bs58Module.default ?? bs58Module;

const XAI_API_KEY = defineSecret("XAI_API_KEY");
const XAI_MODEL = defineString("XAI_MODEL", {
  default: "grok-4-1-fast-non-reasoning",
});
const TREASURY_WALLET = defineString("TREASURY_WALLET", {
  default: "",
});
const SOLANA_RPC_URL = defineString("SOLANA_RPC_URL", {
  default: "https://api.mainnet-beta.solana.com",
});

exports.getWalletSignInNonce = onCall(async (request) => {
  const auth = request.auth;
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const userRef = db.collection("users").doc(auth.uid);
  await ensureUser(userRef);
  const nonce = randomAlphaNumeric(16);
  const issuedAt = new Date().toISOString();

  await userRef.set({
    walletSignInNonce: nonce,
    walletSignInIssuedAt: issuedAt,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  }, {merge: true});

  return {
    domain: "xtracker.app",
    statement: "Sign in to Xtracker",
    uri: "https://xtracker.app",
    version: "1",
    chainId: "solana:mainnet",
    nonce,
    issuedAt,
  };
});

exports.verifyWalletSignIn = onCall(async (request) => {
  const auth = request.auth;
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const email = String(auth.token.email || "").trim().toLowerCase();
  if (!email) {
    throw new HttpsError("failed-precondition", "An email-authenticated account is required.");
  }

  const walletAddress = String(request.data?.walletAddress || "").trim();
  const publicKey = String(request.data?.publicKey || "").trim();
  const signedMessage = String(request.data?.signedMessage || "").trim();
  const signature = String(request.data?.signature || "").trim();
  const signatureType = String(request.data?.signatureType || "").trim().toLowerCase();

  if (!walletAddress || !publicKey || !signedMessage || !signature) {
    throw new HttpsError("invalid-argument", "walletAddress, publicKey, signedMessage, and signature are required.");
  }
  if (signatureType && signatureType !== "ed25519") {
    throw new HttpsError("invalid-argument", "Only ed25519 signatures are supported.");
  }

  const userRef = db.collection("users").doc(auth.uid);
  const userSnap = await userRef.get();
  const user = userSnap.exists ? userSnap.data() : defaultUserDocument();
  if (!user.walletSignInNonce || !user.walletSignInIssuedAt) {
    throw new HttpsError("failed-precondition", "No pending wallet sign-in challenge.");
  }

  const messageBytes = Buffer.from(signedMessage, "base64");
  const signatureBytes = Buffer.from(signature, "base64");
  const publicKeyBytes = Buffer.from(publicKey, "base64");
  const verified = nacl.sign.detached.verify(messageBytes, signatureBytes, publicKeyBytes);
  if (!verified) {
    throw new HttpsError("permission-denied", "Wallet signature verification failed.");
  }

  const derivedAddress = bs58.encode(publicKeyBytes);
  if (derivedAddress !== walletAddress) {
    throw new HttpsError("permission-denied", "Wallet address does not match signed public key.");
  }

  const message = messageBytes.toString("utf8");
  const parsed = parseSiwsMessage(message);
  if (parsed.domain !== "xtracker.app") {
    throw new HttpsError("permission-denied", "Unexpected sign-in domain.");
  }
  if (parsed.address !== walletAddress) {
    throw new HttpsError("permission-denied", "Signed message wallet address mismatch.");
  }
  if (parsed.nonce !== user.walletSignInNonce) {
    throw new HttpsError("permission-denied", "Sign-in nonce mismatch.");
  }
  if (Date.now() - Date.parse(user.walletSignInIssuedAt) > 10 * 60 * 1000) {
    throw new HttpsError("deadline-exceeded", "Sign-in challenge expired.");
  }

  const identityKey = buildIdentityKey(email, walletAddress);
  const canonicalUser = await findCanonicalIdentityUser(identityKey, auth.uid);
  const currentIdentityMatch = user.identityKey === identityKey;
  const emailAlreadyUsed = await hasExistingUserByField("email", email, auth.uid);
  const walletAlreadyUsed = await hasExistingUserByField("walletAddress", walletAddress, auth.uid);
  const isBrandNewIdentity = !canonicalUser && !currentIdentityMatch && !emailAlreadyUsed && !walletAlreadyUsed;
  const quotaData = canonicalUser?.data() ||
      (currentIdentityMatch ? user : null) ||
      (isBrandNewIdentity ? {freeQueriesRemaining: 3, paidQueriesRemaining: 0} : null) ||
      defaultUserDocument();
  await userRef.set({
    ...defaultUserDocument(),
    ...user,
    ...quotaData,
    email,
    identityKey,
    walletAddress,
    walletSignInNonce: admin.firestore.FieldValue.delete(),
    walletSignInIssuedAt: admin.firestore.FieldValue.delete(),
    walletVerifiedAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  }, {merge: true});

  return {
    verified: true,
    walletAddress,
  };
});

exports.analyzeCryptoHotspot = onCall(
  {secrets: [XAI_API_KEY]},
  async (request) => {
    const auth = request.auth;
    if (!auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }

    const keyword = String(request.data?.keyword || "").trim();
    const timeRange = String(request.data?.timeRange || "6H").trim();
    if (!keyword) {
      throw new HttpsError("invalid-argument", "keyword is required.");
    }

    const userRef = db.collection("users").doc(auth.uid);
    const cacheRef = db.collection("analysis_cache").doc(
        `${keyword.toLowerCase()}__${timeRange.toLowerCase()}`
            .replace(/[^a-z0-9_]+/g, "_")
            .slice(0, 120),
    );

    const user = await ensureUser(userRef);
    if ((user.freeQueriesRemaining + user.paidQueriesRemaining) <= 0) {
      throw new HttpsError("resource-exhausted", "Query limit reached.");
    }

    const cacheSnap = await cacheRef.get();
    const cacheData = cacheSnap.data();
    if (cacheSnap.exists && cacheData?.expiresAt?.toMillis?.() > Date.now()) {
      await decrementQuota(userRef);
      await saveHistory(userRef, cacheData.report);
      return cacheData.report;
    }

    const report = await analyzeWithGrok({
      keyword,
      timeRange,
      apiKey: XAI_API_KEY.value(),
      model: XAI_MODEL.value(),
    });

    await decrementQuota(userRef);
    await cacheRef.set({
      report,
      expiresAt: admin.firestore.Timestamp.fromMillis(Date.now() + 10 * 60 * 1000),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    }, {merge: true});
    await saveHistory(userRef, report);

    return report;
  },
);

exports.getPaymentAddress = onCall(async (request) => {
  const auth = request.auth;
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const wallet = TREASURY_WALLET.value();
  if (!wallet) {
    throw new HttpsError("failed-precondition", "TREASURY_WALLET is not configured.");
  }

  const intentRef = db.collection("users")
      .doc(auth.uid)
      .collection("paymentIntents")
      .doc();
  const amountSol = 0.1;
  const amountLamports = 100_000_000;
  const reference = bs58.encode(crypto.randomBytes(32));
  const memo = `xtracker:${intentRef.id}`;
  const solanaPayUrl = buildSolanaPayUrl({
    treasuryWallet: wallet,
    amountSol,
    reference,
    label: "Xtracker",
    message: "Unlock 30 more Xtracker credits",
    memo,
  });

  await intentRef.set({
    amountSol,
    amountLamports,
    credits: 30,
    treasuryWallet: wallet,
    reference,
    memo,
    status: "pending",
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  return {
    intentId: intentRef.id,
    treasuryWallet: wallet,
    amountSol,
    amountLamports,
    credits: 30,
    reference,
    solanaPayUrl,
  };
});

exports.verifyPayment = onCall(async (request) => {
  const auth = request.auth;
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const intentId = String(request.data?.intentId || "").trim();
  if (!intentId) {
    throw new HttpsError("invalid-argument", "intentId is required.");
  }

  const intentRef = db.collection("users")
      .doc(auth.uid)
      .collection("paymentIntents")
      .doc(intentId);
  const intentSnap = await intentRef.get();
  if (!intentSnap.exists) {
    throw new HttpsError("not-found", "Payment intent not found.");
  }
  const intent = intentSnap.data();
  if (intent.status === "verified") {
    return {verified: true, credits: intent.credits, status: "verified"};
  }

  const signature = await findMatchingPaymentSignature(intent);
  if (!signature) {
    return {verified: false, credits: intent.credits, status: "pending"};
  }

  const transaction = await fetchSolanaTransaction(signature);

  const userRef = db.collection("users").doc(auth.uid);
  await db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    const userData = userSnap.exists ? userSnap.data() : defaultUserDocument();
    tx.set(userRef, {
      ...defaultUserDocument(),
      ...userData,
      paidQueriesRemaining: Number(userData.paidQueriesRemaining || 0) + Number(intent.credits || 30),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    }, {merge: true});
    tx.set(intentRef, {
      status: "verified",
      signature,
      verifiedAt: admin.firestore.FieldValue.serverTimestamp(),
    }, {merge: true});
  });

  return {verified: true, credits: intent.credits, status: "verified"};
});

async function ensureUser(userRef) {
  const snap = await userRef.get();
  if (snap.exists) {
    return snap.data();
  }
  const data = {
    ...defaultUserDocument(),
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  };
  await userRef.set(data, {merge: true});
  return defaultUserDocument();
}

async function findCanonicalIdentityUser(identityKey, currentUid) {
  const snapshot = await db.collection("users")
      .where("identityKey", "==", identityKey)
      .limit(10)
      .get();

  const candidates = snapshot.docs.filter((doc) => doc.id !== currentUid);
  if (!candidates.length) return null;

  return candidates.sort((left, right) => {
    const leftUpdated = left.get("updatedAt")?.toMillis?.() || 0;
    const rightUpdated = right.get("updatedAt")?.toMillis?.() || 0;
    return rightUpdated - leftUpdated;
  })[0];
}

async function hasExistingUserByField(field, value, currentUid) {
  const snapshot = await db.collection("users")
      .where(field, "==", value)
      .limit(1)
      .get();
  return snapshot.docs.some((doc) => doc.id !== currentUid);
}

function defaultUserDocument() {
  return {
    freeQueriesRemaining: 0,
    paidQueriesRemaining: 0,
  };
}

function buildIdentityKey(email, walletAddress) {
  return `${email.trim().toLowerCase()}::${walletAddress.trim()}`;
}

function randomAlphaNumeric(length) {
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
  let result = "";
  for (let i = 0; i < length; i += 1) {
    result += alphabet[Math.floor(Math.random() * alphabet.length)];
  }
  return result;
}

function buildSolanaPayUrl({treasuryWallet, amountSol, reference, label, message, memo}) {
  const params = new URLSearchParams({
    amount: amountSol.toFixed(9).replace(/0+$/, "").replace(/\.$/, ""),
    reference,
    label,
    message,
    memo,
  });
  return `solana:${treasuryWallet}?${params.toString()}`;
}

function parseSiwsMessage(message) {
  const lines = message.split("\n");
  const domainMatch = lines[0]?.match(/^(.*) wants you to sign in with your Solana account:$/);
  const address = lines[1]?.trim();
  const nonce = lines.find((line) => line.startsWith("Nonce: "))?.replace("Nonce: ", "").trim();
  return {
    domain: domainMatch?.[1]?.trim() || "",
    address: address || "",
    nonce: nonce || "",
  };
}

async function decrementQuota(userRef) {
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(userRef);
    const data = snap.exists ? snap.data() : defaultUserDocument();
    const free = Number(data.freeQueriesRemaining || 0);
    const paid = Number(data.paidQueriesRemaining || 0);

    if ((free + paid) <= 0) {
      throw new HttpsError("resource-exhausted", "Query limit reached.");
    }

    tx.set(userRef, {
      freeQueriesRemaining: free > 0 ? free - 1 : free,
      paidQueriesRemaining: free > 0 ? paid : paid - 1,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    }, {merge: true});
  });
}

async function saveHistory(userRef, report) {
  await userRef.collection("history").add({
    report,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });
}

async function analyzeWithGrok({keyword, timeRange, apiKey, model}) {
  const body = {
    model,
    store: false,
    input: [
      {
        role: "system",
        content: [
          {
            type: "input_text",
            text:
              "You are an analyst for a crypto intelligence app. " +
              "Return strict JSON only with keys: keyword, timeRange, generatedAt, heatScore, sentimentScore, summary, coreNarratives, keyEvents, kolActivity, tradingSignals, riskFlags, sources. " +
              "sources must be an array of {author, handle, engagement, url, excerpt}. " +
              "heatScore must be 0-100, sentimentScore must be -100 to 100, all list fields must be arrays of strings, generatedAt must be an ISO timestamp.",
          },
        ],
      },
      {
        role: "user",
        content: [
          {
            type: "input_text",
            text:
              `Analyze Crypto Twitter / X discussion for keyword "${keyword}" in time range ${timeRange}. ` +
              "Use x_search to inspect current public discussion on X. " +
              "Focus on heat, narratives, key events, KOL activity, sentiment, trading signals, risk flags, and source posts with URLs.",
          },
        ],
      },
    ],
    tools: [
      {type: "x_search"},
    ],
  };

  const response = await fetch("https://api.x.ai/v1/responses", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Authorization": `Bearer ${apiKey}`,
    },
    body: JSON.stringify(body),
  });

  if (!response.ok) {
    const errorBody = await response.text();
    throw new HttpsError("internal", `xAI request failed: ${response.status} ${errorBody}`);
  }

  const payload = await response.json();
  const text = extractOutputText(payload);
  const parsed = safeJsonParse(text);
  if (!parsed) {
    throw new HttpsError("internal", "xAI returned non-JSON output.");
  }

  return normalizeReport(parsed, keyword, timeRange);
}

function extractOutputText(payload) {
  if (typeof payload.output_text === "string" && payload.output_text.trim()) {
    return payload.output_text.trim();
  }

  const chunks = [];
  for (const item of payload.output || []) {
    if (!Array.isArray(item.content)) continue;
    for (const content of item.content) {
      if (content.type === "output_text" && typeof content.text === "string") {
        chunks.push(content.text);
      }
    }
  }
  return chunks.join("\n").trim();
}

function safeJsonParse(text) {
  const trimmed = text.trim();
  try {
    return JSON.parse(trimmed);
  } catch (error) {
    const fenced = trimmed.match(/```json\s*([\s\S]*?)```/i) || trimmed.match(/```\s*([\s\S]*?)```/i);
    if (fenced) {
      try {
        return JSON.parse(fenced[1].trim());
      } catch (innerError) {
        return null;
      }
    }
    return null;
  }
}

function normalizeReport(parsed, keyword, timeRange) {
  return {
    keyword: String(parsed.keyword || keyword).trim(),
    timeRange: String(parsed.timeRange || timeRange).trim(),
    generatedAt: String(parsed.generatedAt || new Date().toISOString()),
    heatScore: clampNumber(parsed.heatScore, 0, 100, 50),
    sentimentScore: clampNumber(parsed.sentimentScore, -100, 100, 0),
    summary: String(parsed.summary || ""),
    coreNarratives: ensureStringList(parsed.coreNarratives),
    keyEvents: ensureStringList(parsed.keyEvents),
    kolActivity: ensureStringList(parsed.kolActivity),
    tradingSignals: ensureStringList(parsed.tradingSignals),
    riskFlags: ensureStringList(parsed.riskFlags),
    sources: ensureSourceList(parsed.sources),
  };
}

function ensureStringList(value) {
  return Array.isArray(value) ? value.map((item) => String(item)).filter(Boolean) : [];
}

function ensureSourceList(value) {
  if (!Array.isArray(value)) return [];
  return value.map((item) => ({
    author: String(item.author || ""),
    handle: String(item.handle || ""),
    engagement: clampNumber(item.engagement, 0, Number.MAX_SAFE_INTEGER, 0),
    url: String(item.url || ""),
    excerpt: String(item.excerpt || ""),
  })).filter((item) => item.url || item.excerpt);
}

function clampNumber(value, min, max, fallback) {
  const number = Number(value);
  if (!Number.isFinite(number)) return fallback;
  return Math.max(min, Math.min(max, Math.round(number)));
}

async function fetchSolanaTransaction(signature) {
  const response = await fetch(SOLANA_RPC_URL.value(), {
    method: "POST",
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify({
      jsonrpc: "2.0",
      id: 1,
      method: "getTransaction",
      params: [
        signature,
        {
          commitment: "confirmed",
          encoding: "jsonParsed",
          maxSupportedTransactionVersion: 0,
        },
      ],
    }),
  });

  if (!response.ok) {
    throw new HttpsError("internal", `Solana RPC failed: ${response.status}`);
  }

  const payload = await response.json();
  return payload.result;
}

async function fetchSignaturesForAddress(address) {
  const response = await fetch(SOLANA_RPC_URL.value(), {
    method: "POST",
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify({
      jsonrpc: "2.0",
      id: 1,
      method: "getSignaturesForAddress",
      params: [
        address,
        {
          limit: 20,
        },
      ],
    }),
  });

  if (!response.ok) {
    throw new HttpsError("internal", `Solana RPC failed: ${response.status}`);
  }

  const payload = await response.json();
  return payload.result || [];
}

async function findMatchingPaymentSignature(intent) {
  const signatures = await fetchSignaturesForAddress(intent.reference);
  for (const item of signatures) {
    const signature = item.signature;
    if (!signature) continue;
    const transaction = await fetchSolanaTransaction(signature);
    if (transactionContainsTransfer(transaction, intent.treasuryWallet, intent.amountLamports)) {
      return signature;
    }
  }
  return null;
}

function transactionContainsTransfer(transaction, destinationWallet, expectedLamports) {
  if (!transaction?.transaction?.message?.instructions) return false;
  return transaction.transaction.message.instructions.some((instruction) => {
    const parsed = instruction.parsed;
    if (!parsed || parsed.type !== "transfer") return false;
    const info = parsed.info || {};
    return info.destination === destinationWallet && Number(info.lamports) === Number(expectedLamports);
  });
}
