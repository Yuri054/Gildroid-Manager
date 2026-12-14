# Floe Connect

How Floe apps on the same network find each other and hand music over: a phone sending what
it's playing to a computer or a TV, as Spotify Connect does. Version 1. The Android app
implements both sides: it finds devices and sends to them (the Connect sheet, opened by the
devices button in the player), and it receives (Settings, Streaming, "Let other devices play
here"). A Floe for computers or TVs only needs to follow this page to join in.

## Finding devices

A device that can play announces itself over mDNS / DNS-SD:

- Service type: `_floe-connect._tcp`
- Instance name: the device's name as people know it ("Living room TV", "Study PC")
- Port: 47700 if it's free, otherwise any
- TXT records:
  - `id`: a random id the device keeps for good (a UUID), so it isn't listed twice and doesn't
    list itself
  - `kind`: `phone`, `tablet`, `computer`, `tv` or `speaker` (for its icon)
  - `v`: the protocol version, `1`

A device stops announcing when "Let other devices play here" (or its equivalent) is off.

## Talking

Plain HTTP/1.1 to the device's address and port, JSON bodies in UTF-8, one request per
connection (`Connection: close`). Answers are JSON with `"ok": true`, or `"ok": false` and an
`"error"` to show the person.

| Status | Means |
| --- | --- |
| 200 | Done |
| 400 | The request couldn't be read, or the action doesn't exist |
| 401 | The sender isn't signed in as the same person (see below) |
| 404 | No such path |
| 409 | Nothing it was sent can be played here (none of the songs' servers are on this device) |

### Who may play

Every request except `GET /v1/info` carries `auth`: the sender's sign-in to one of its music
servers, as the Subsonic API takes it.

```json
"auth": { "server": "https://music.example.com", "user": "alex", "salt": "c19b2d", "token": "26719a1196d2a940705a59634eb18eab" }
```

(`"hex": "…"` in place of `salt` and `token` for servers that only take the password.)

The receiver accepts it only if:

1. it is signed in to a server at that address (compared after tidying: scheme, no trailing
   slash or `/rest`) as that user, and
2. that server accepts the sign-in: the receiver calls `ping` there with the sender's `u`, `t`
   and `s`. A sign-in that passed is remembered while the app runs.

So only someone signed in as you, to your server, can play on your devices. The token is only
good for that one salt, but it travels unencrypted on the local network, just as it does to a
server on plain http.

### GET /v1/info

No sign-in needed. What the device is.

```json
{ "protocol": 1, "app": "Floe", "id": "6f1c…", "name": "Living room TV", "kind": "tv" }
```

### POST /v1/play

Hand the music over. The receiver replaces its queue with these songs and starts at `index`,
`positionMs` into it, playing unless `playing` is false. The sender then pauses its own.

```json
{
  "protocol": 1,
  "auth": { … },
  "from": { "id": "a3e0…", "name": "Pixel 9" },
  "songs": [
    { "id": "tr-123", "server": "https://music.example.com", "title": "M.I.A.", "artist": "Avenged Sevenfold",
      "album": "City of Evil", "albumId": "al-9", "coverArt": "al-9", "duration": 528, "track": 11 }
  ],
  "index": 0,
  "positionMs": 73000,
  "playing": true
}
```

Each song is a Subsonic song (its fields as `getSong` gives them) with its ids as **its own
server** knows them, and `server`, that server's address. Floe can play from more than one
server at once and marks ids from the others internally, but on the wire they're always plain.
The receiver plays songs from servers it's also signed in to and skips the rest (moving
`index` on to the next it can play). Answers `{"ok": true, "songs": 12}`, the number it took.

### POST /v1/control

```json
{ "protocol": 1, "auth": { … }, "action": "pause" }
```

`action` is `play`, `pause`, `next`, `previous`, or `seek` with `positionMs`.

### POST /v1/state

What it's playing now (POST, as it carries `auth`).

```json
{ "ok": true, "playing": true, "index": 3, "queueLength": 12, "positionMs": 73000, "song": { …as in /v1/play… } }
```

## Later

Things a later version may add, as new paths or fields (old receivers ignore fields they don't
know): the whole queue in `/v1/state`, volume, a device pushing its state to the sender instead
of being asked, and pairing for devices signed in as someone else.
