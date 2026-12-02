# Firebase Cloud Functions (Al-Mamo Store RBAC)

These Cloud Functions use the `firebase-admin` SDK (Application Default Credentials — **never** embed a Service Account Private Key in the repository or APK) to enforce server-side membership creation and role updates on `stores/mamo-main`.

## Setup & Deployment

```bash
cd functions
npm install
firebase functions:secrets:set OWNER_UID
firebase deploy --only functions,firestore:rules
```

1. When prompted by `firebase functions:secrets:set OWNER_UID`, paste your Firebase Auth UID for the sole Owner account.
2. Also set the exact same UID in `configuredOwnerUid()` inside `/firestore.rules` and in the AI Studio **Secrets** panel as `OWNER_UID`.
