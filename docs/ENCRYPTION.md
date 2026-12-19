# End-to-end encryption

How Lambrk encrypts chats, what it protects, and where it stops. Code is the source of truth; file names are given so each claim can be checked.

## 1. Summary

- Chats are encrypted by default. Encryption is **in force** only once every member has published a key; until then messages are readable by the server.
- Android only. The website cannot read or send encrypted messages.
- Each account has one P-256 key pair, created on the phone. Each message has its own AES-256-GCM key.
- The server stores and forwards ciphertext. It never receives a private key in the clear or a PIN.
- There is **no forward secrecy**, and senders are **not cryptographically verified** (see section 10).

| Where | Code |
| --- | --- |
| Cryptography (no Android dependencies) | app `core/crypto/E2eeCrypto.kt` |
| Keys on the phone, sealing and opening | app `core/crypto/E2eeManager.kt` |
| Attachment decryption | app `core/crypto/E2eeFiles.kt`, `PreparedFile.kt` |
| Public keys, backups, per-chat switch | backend `src/modules/e2ee/e2eeRoutes.ts` |
| What the server accepts in an encrypted chat | backend `src/utils/e2ee.ts`, `src/modules/messages/messagesRoutes.ts` |

## 2. Primitives

| Purpose | Algorithm |
| --- | --- |
| Identity key | ECDH on NIST P-256 (`secp256r1`) |
| Message and file encryption | AES-256-GCM, 96-bit random IV, 128-bit tag |
| Key derivation | HKDF with HMAC-SHA256, one output block, all-zero salt |
| PIN backup | PBKDF2-HMAC-SHA256, 310,000 rounds, 128-bit random salt, then AES-256-GCM |
| Security code | SHA-256 |

## 3. Keys

**Creation.** When an account signs in and has no key anywhere, the app makes one quietly and publishes the public half. If the account already has a key from another phone, the app does not replace it; the person chooses in Chat info, because a new key cuts the old phone off.

**Storage on the phone.** The private key is encrypted with an AES key held in the Android Keystore and kept in app preferences. A copy restored from a phone backup cannot be opened, because the Keystore key does not travel.

**PIN backup (optional).** The private key is locked with a PIN of at least 6 characters and stored on the server. Restoring needs the PIN. Removing the backup deletes the server copy.

**Loss.** Without the phone and without a backup, encrypted messages cannot be recovered by anyone.

## 4. Sending a message

1. The app asks `GET /api/e2ee/conversations/:id` for the chat's state and every member's public key.
2. If any member has no key, sending an encrypted message fails with their name.
3. A random 256-bit content key and IV are generated.
4. The payload is encrypted with AES-GCM. The additional authenticated data (AAD) is `conversationId|senderId`, so a ciphertext cannot be moved to another chat or attributed to another member id without failing to open.
5. For each member (and the sender), the content key is wrapped: `ECDH(senderPrivate, memberPublic)`, then HKDF with info `lambrk|conversationId|senderId|memberId`, then AES-GCM.
6. The result is sent as the message `content`.

### Wire format

`e2ee1:` followed by JSON:

```json
{
  "v": 1,
  "from": "<sender public key, base64 X.509>",
  "iv": "<base64>",
  "ct": "<base64 ciphertext and tag>",
  "keys": { "<userId>": { "iv": "<base64>", "k": "<base64 wrapped content key>" } }
}
```

The server limits an encrypted `content` to 30,000 characters. Plain messages are limited to 2,000.

### Payload (inside `ct`)

| Field | Meaning |
| --- | --- |
| `t` | The words |
| `f` | Attachment: `name`, `mime`, `key`, `iv`, `size`, `w`, `h` |
| `g` | A place: `lat`, `lon` |

## 5. Attachments

- A separate random key and IV encrypt the file bytes. Both travel inside the message payload.
- The server receives `application/octet-stream` named `encrypted`, and cannot tell a photo from a document.
- Photos are resized to at most 2048 pixels and re-encoded as JPEG on the phone first, which removes EXIF data including location. GIFs, videos and documents are sent as they are.
- The limit is 25 MB (files are held in memory to encrypt them). Unencrypted chats allow 50 MB.
- On the way back, an OkHttp interceptor decrypts `/api/conversations/files/:id` responses using keys held only in memory.

## 6. Location

- A current or live location is sealed as `g`. `POST /api/conversations/:id/location` then carries `content` instead of coordinates.
- A live location update re-seals the new position and replaces `content`. A share that began encrypted stays encrypted even if the chat's switch changes.
- Showing a map loads Google Maps with the coordinates, so **Google sees the spot and the device's IP address**.

## 7. Forwarding

The server cannot re-lock a message for other people, so the phone opens it and sends it again, encrypted for the destination. Forwarding into a chat that is not encrypted makes that copy readable by the server. The forward count of such a copy is reported by the app and cannot be verified by the server.

## 8. Storage on the phone

| Data | On disk |
| --- | --- |
| Saved messages (offline reading) | As received: encrypted content stays locked |
| Saved attachments | As received: encrypted files stay locked |
| Videos and documents opened from a chat | **Decrypted** copy in the app cache until signed out or cleared by Android |
| Pictures | Not written to the image cache |
| Private key | Locked by the Android Keystore |

Saved data is in `noBackupFilesDir`, separate for each account, and deleted on sign-out.

## 9. What the server can see

Who is in each chat, who sent each message and when, the general message type, ciphertext size, the number of recipients, reactions (in the clear), reply links, read and delivery times, typing, how long a live location lasts, the forward mark and count, public keys, device model, OS and app version, and IP addresses of key and encryption changes.

## 10. Known limitations

1. **Sender keys are not checked.** A recipient derives the wrapping key from the `from` key inside the message and does not compare it with the key known for that member. A malicious or compromised server, which knows all public keys, could forge a message that appears to come from a member. Fix: reject or flag a message whose `from` differs from the keys the phone has recorded for that sender.
2. **Keys come from the server.** A server could publish its own key for a member. The app follows key changes automatically and shows a notice; only comparing security codes in person detects a substitution.
3. **No forward secrecy.** Messages use long-term keys. If a private key leaks, every message sealed to or from it can be opened.
4. **One phone per account.** There is no multi-device protocol.
5. **A weak PIN weakens the backup.** The server holds the backup, so a short or guessable PIN can be attacked offline.
6. **Child safety reports** send the reporter's latest opened messages to Lambrk.
7. **Metadata is not hidden** (section 9).
8. **Link cards reveal links** to the server (section 12).

This design has not had an independent security audit.

## 11. Security code

Both public keys are sorted, joined with `|` and hashed with SHA-256. Six groups of five digits are taken from the digest. Both phones show the same number for the same pair of keys.

## 12. Features in encrypted chats

In an encrypted chat there are no AI reply suggestions, catch-up summaries or automatic moderation of message text.

**Link cards still use the server.** To draw a card for a web link, the app sends that link to `GET /api/conversations/link-preview`, even from an encrypted chat. Lambrk links are likewise looked up. The server therefore learns those addresses.

 Notifications say "Encrypted message" until the phone fetches and opens it.

## 13. Server API

All require a signed-in user.

| Method and path | Purpose |
| --- | --- |
| `GET /api/e2ee/keys/me` | My public key and PIN backup |
| `PUT /api/e2ee/keys/me` | Set or replace my key: `publicKey`, `backup` (or null), `device`, `osVersion`, `appVersion` |
| `GET /api/e2ee/conversations/:id` | `encrypted` (in force), `wanted` (switch), members and public keys |
| `POST /api/e2ee/conversations/:id` | `enabled` true or false. Off in a group needs an admin |

Key and encryption changes are recorded in the `encryption_events` table.

In an encrypted chat the server refuses plain message text, plain file uploads and plain coordinates with status 409.
