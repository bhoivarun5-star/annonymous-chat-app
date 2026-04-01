# Privacy Chat App

Privacy-first anonymous chat platform built with Spring Boot, Firestore, JWT, raw WebSockets, and a static browser UI.

## What it does
- Registers and logs in users
- Stores exact location privately
- Shows only username and approximate distance publicly
- Sends consent-based chat requests
- Opens real-time chats after acceptance
- Supports typing indicators, emoji reactions, presence, and WebRTC signaling
- Auto-expires inactive chats after 24 hours

## Run locally
1. Optional: set `FIREBASE_CREDENTIALS_PATH` or `GOOGLE_APPLICATION_CREDENTIALS` if you want Firestore-backed persistence.
2. If you skip Firebase credentials, the app runs with in-memory local storage so the auth and chat flows still work.
3. Set `APP_JWT_SECRET` and `APP_ENCRYPTION_SECRET`.
4. Start the app:

```bash
cd privacy-chat-app
mvn spring-boot:run
```

Open:
- `http://localhost:8090`

## Deploy on Render
1. Push this project to GitHub.
2. Create a new Render Web Service from the repository.
3. Choose `Docker` as the runtime, or sync the repo as a Render Blueprint so it uses `render.yaml`.
4. Make sure the instance type is `Free`.
5. Render builds the Dockerfile in the project root. The Dockerfile runs `mvn clean package -DskipTests` in a build stage and starts with `java -jar app.jar`.
6. Set the runtime secrets in Render:
   - `APP_JWT_SECRET`
   - `APP_ENCRYPTION_SECRET`
7. Optional: if you want Firestore-backed persistence on Render, add `FIREBASE_PROJECT_ID` and `FIREBASE_CREDENTIALS_JSON` in the Render dashboard.
8. The app listens on Render's assigned `PORT` automatically.

## GitHub
Keep secrets out of the repository. `.gitignore` already excludes build output, logs, runtime uploads, and Firebase credential files.

## Firestore collections
- `users`
- `presence`
- `chatRequests`
- `chats`
- `blocks`
- `reports`
- `activity`

When no Firebase credentials are supplied, these collections are backed by an in-memory store for local development.

## Security notes
- Only usernames are public.
- Email and exact coordinates are never returned to other users.
- Message bodies are encrypted before storage.
- JWT is used for REST and WebSocket authentication.
- `GET /api/auth/me`, profile updates, location updates, and logout require a valid JWT.
