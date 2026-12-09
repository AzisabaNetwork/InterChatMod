# InterChatMod

English | [日本語](https://github.com/AzisabaNetwork/InterChatMod/blob/main/README.ja.md)

---

Cross-server chat mod for Minecraft.

## ⚠️ Very Important

Run `/interchataccount` in-game and choose **Link Minecraft account**. The default API is `interchat-api.azisaba.net` and the default Minecraft verification proxy is `interchat-verify.azisaba.net`. For a custom deployment, configure both addresses. The same screen can revoke this client's session.

Fabric 1.16.5 adds the bundled GTS Root R4 to the Java 8 trust store used for connections to the default InterChat API.

Also, messages you sent to a guild will be logged to prevent abuse.
See [Private Policy](https://www.azisaba.net/privacy-policy/) ([English translation](https://gist.github.com/acrylic-style/262d36c861678f31f104da87393fee61)) for details on what data we collect and how we use it.

If you are not comfortable with this, don't use this mod or, you can override the API host in the config.

Deletion of your message data can be requested by contacting us at our [Discord server](https://azisaba.dev).

This mod currently has the following limitations:
- English support is experimental. Client-side is fully translated, but server-side is not. For example, command responses will be in Japanese.
- Creation of guilds is not supported yet. You can only create guilds through the Minecraft server. If you are using the default API host, you can create guilds by connecting to the `mc.azisaba.net` and typing `/guild create <name>`.

## Fabric

### 26.4

- Required: [Fabric API](https://modrinth.com/mod/fabric-api) and [YetAnotherConfigLib](https://modrinth.com/mod/yacl)
- Optional: [Mod Menu](https://modrinth.com/mod/modmenu) for the settings screen

### 1.21.11, 26.1.2 and 26.2–26.3

#### Required mods

- [fabric-api](https://modrinth.com/mod/fabric-api)
- [Cloth Config API](https://modrinth.com/mod/cloth-config)

#### Optional but recommended mods

- [Mod Menu](https://modrinth.com/mod/modmenu)

### 1.19.4 - 1.21.8

#### Required mods

- [fabric-api](https://modrinth.com/mod/fabric-api)
- [owo-lib](https://modrinth.com/mod/owo-lib/version/0.11.3+1.20.2)

#### Optional but recommended mods

- [Mod Menu](https://modrinth.com/mod/modmenu)

### 1.16.5, 1.17.1 and 1.18.2

#### Required mods

- [fabric-api](https://modrinth.com/mod/fabric-api)
- [Mod Menu](https://modrinth.com/mod/modmenu)

## Forge and NeoForge

- Forge supports Minecraft 1.20.1.
- NeoForge supports Minecraft 1.21.1, 26.2, 26.3, and 26.4.
- The InterChat settings button in the Mods list opens the account screen.

## How to use

- Use `/interchataccount` for account linking, unlinking, and settings. On Fabric, Mod Menu also opens the account screen.
- Use `/reconnectinterchat` to reconnect with the linked account.
- `/cgs <guild> [message]` to select a guild or chat in a guild.
- `/cg <message>` to chat in the guild previously selected with `/cgs`.
- `Chat without command` config to make default chat guild chat. Prefix with '!' to temporarily disable.

## Building 

`./gradlew build`

## Links

- [InterChat](https://github.com/AzisabaNetwork/InterChat) – Server-side plugin for Spigot, Paper and Velocity.
- [InterChatServer](https://github.com/AzisabaNetwork/InterChatServer) – HTTP and WebSocket API for InterChatMod.
- [GuildChatDiscord](https://github.com/AzisabaNetwork/GuildChatDiscord) – Discord Bot for InterChat.
