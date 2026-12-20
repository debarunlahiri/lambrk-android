# Messaging

Behaviour of chats in the Android app. Encryption has its own page: [ENCRYPTION.md](ENCRYPTION.md).

## Message types

`TEXT`, `IMAGE`, `GIF`, `VIDEO`, `FILE`, `LOCATION`, `LIVE_LOCATION`. Shared posts and profiles are text messages holding a lambrk.com link, drawn as cards.

## Limits

| Item | Limit |
| --- | --- |
| Text | 2,000 characters |
| Attachment | 50 MB, or 25 MB in an encrypted chat |
| Group members | 32 |
| Messages selected for forwarding | 30 |
| Re-sends from the phone in one forward (messages x chats) | 50 |
| Chats in one forward | 10, or 1 for a message forwarded many times |

## Forwarding

- Long-press a message, then **Forward**, or **Select** to tick several. An album is selected as one.
- Copies arrive in their original order and are marked **Forwarded**.
- Each pass adds one to `forwardCount`. At 5 the message is **Forwarded many times** and goes to one chat at a time. The number is `MANY_FORWARDS` in both the app (`Models.kt`) and backend (`messagesRoutes.ts`).
- With no encryption involved the server copies the message. Otherwise the phone sends it again.
- A forwarded live location becomes a fixed spot.

## Location

- **Attach, then Location** opens a screen with a map: send the current spot, or share live for 15 minutes, 1 hour or 8 hours.
- A live share runs in a foreground service with a notification, asking for the position every 2 seconds. One live share per person per chat.
- Positions travel over the WebSocket in both directions; the sending phone falls back to HTTP when the socket is down or doesn't answer within 3 seconds, and viewers fall back to polling. On the map the picture glides from each position to the next; the map itself is re-centred only when the person nears its edge or the zoom changes, keeping the old map until the new one is drawn. While a share is running, the crosshairs button on the full screen fixes the person's picture in the middle and slides a larger map under it. In that mode Google's own logo and links are off screen, and the app shows a text credit instead.
- When a share is stopped, runs out, or the sharer switches location off, viewers see **Live location ended** with the last place and time.
- Tapping a location message opens a full map, **Open in Google Maps**, and **Stop sharing** for your own.
- For someone else's location, that screen also shows the straight-line distance from you, updated every few seconds while it is open, and **Route from me in Google Maps** for the road route. Your own position is not sent to Lambrk or the chat for this.
- Maps use Google's keyless embed page in a WebView. It is not a formally supported API; the Maps SDK with a key is the supported alternative.

## Movement on live locations

The sharing phone sends its speed: **Idle** below 0.7 m/s, **Walking** below 7 km/h, **Moving** below 30 km/h, then **Moving fast**. After a minute without a position, viewers see how long it has been. In encrypted chats the speed is sealed with the coordinates.

## Sending attachments

Picked photos, videos, GIFs and documents open in a preview first, each with its own caption box; nothing is uploaded until Send. While uploading they show at the bottom of the chat with a percentage, and several photos sent together share one. Captions of encrypted files are encrypted with the message.

## Downloads

Photos and GIFs go to `Pictures/Lambrk`, videos to `Movies/Lambrk`, documents to `Download/Lambrk`. Each attachment someone else sent (never your own) has a **Download** button in the chat and on **Media and documents**; albums and that screen offer **Download all**. Files save one at a time with a progress notification, and the button is replaced by **Saved**. Saved files are ordinary unencrypted files that other apps can read.

## Online and last seen

You show as **Online** while the app is on screen: it holds the WebSocket then, and closes it when you leave. About 5 seconds later others see "Last seen", and their open screens update by themselves. Push handling and live location updates sent from the background don't mark you online. Saved offline chats never show anyone as online.

## Offline reading

Code: `core/offline/OfflineStore.kt` and `MessageRepositoryImpl`.

- Saved: the chat list and up to 200 messages for each chat.
- After the list loads, up to 30 changed chats are saved in the background.
- Pictures are saved on any connection; videos and documents only on unmetered networks, or when opened.
- Each account has up to 500 MB of attachments; the oldest go first.
- Without a connection the app shows what was saved and says so. Sending needs a connection.
- Messages deleted or hidden are removed from the saved copy when the phone next learns of it.
- Signing out deletes that account's saved data.

## Reporting a group

**Report group** in the group's details asks for a reason. The latest messages are sent for review (for an encrypted group, your phone opens the last five and sends them), no one in the group is told, and you can leave the group and delete the chat at the same time.
