# Xtracker Sanitized Export

This folder is a public-safe export of the Xtracker project for GitHub upload.

Documentation:
- [privacy-policy.md](./privacy-policy.md)
- [terms&conditions.md](./terms&conditions.md)
- [copyright.md](./copyright.md)
- [license.md](./license.md)

Public legal pages for GitHub Pages:
- [docs/index.html](./docs/index.html)
- [docs/privacy.html](./docs/privacy.html)
- [docs/terms.html](./docs/terms.html)

Included:
- Android app source and Gradle build files
- Firebase Functions source
- Firestore rules
- Gradle wrapper and version catalog

Excluded:
- Release keystore files
- Signing passwords
- Local SDK paths
- Firebase production config files
- Functions environment files
- Build outputs and installed dependencies
- Personal screenshots, docs, and media not required for source review

Before building locally:
1. Copy `app/google-services.json.example` to `app/google-services.json` and replace placeholder values with your own Firebase project config.
2. Copy `keystore.properties.example` to `keystore.properties` and fill in your own release signing values if you need release builds.
3. Copy `.firebaserc.example` to `.firebaserc` and set your Firebase project id.
4. Run `npm install` inside `functions/` to restore backend dependencies.

Notes:
- The app build script still references Firebase and optional release signing.
- Cloud Functions secrets such as `XAI_API_KEY` must be configured in Firebase separately.

GitHub Pages:
1. Upload the contents of `github-upload/xtracker-sanitized/` to a public GitHub repository.
2. In GitHub repository settings, enable Pages from the `main` branch and `/docs` folder.
3. Use the generated public URLs for store submission, typically:
   - `https://<your-github-username>.github.io/<repo-name>/privacy.html`
   - `https://<your-github-username>.github.io/<repo-name>/terms.html`
