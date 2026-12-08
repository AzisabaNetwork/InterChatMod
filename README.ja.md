# InterChatMod

[English](https://github.com/AzisabaNetwork/InterChatMod/blob/main/README.md) | 日本語

---

サーバーをまたいだチャットができるMod

## ⚠️ とても重要

Fabric 26.1.2 / 26.2 は、Minecraft アカウントの連携後に InterChat API へ HTTPS と WSS で接続します。
それ以前のクライアントは、保存した API キーを使ってアジ鯖と Cloudflare がホストする `api-ktor.azisaba.net` に接続します。

### Minecraft アカウント連携（Fabric 26.1.2 / 26.2）

1. Mod Menu の InterChat 設定、またはゲーム内の `/interchataccount` を開きます。
2. 「Minecraft アカウントを連携」を選び、接続先を確認して同意します。起動中の Minecraft アカウントで本人確認します。

既定の接続先は API が `interchat-api.azisaba.net`、本人確認用 Velocity が `interchat-verify.azisaba.net` です。独自の API を利用する場合は、設定で API ホストと対応する本人確認サーバーの両方を指定します。

次回起動時は `config/interchat-sessions/` に保存した更新トークンでセッションを再開します。同じ画面の「連携を解除」でサーバー上のセッションを失効させられます。

ギルドに送信されたメッセージは、悪用を防ぐためログに記録されます。
詳しくは、[プライバシーポリシー](https://www.azisaba.net/privacy-policy/) ([英語訳](https://gist.github.com/acrylic-style/262d36c861678f31f104da87393fee61))をお読みください。

メッセージデータの取得などを行われたくない場合は、このModを使用しない、もしくはAPIホストを設定で書き換えてください。

メッセージの削除は[azisaba.devのDiscordサーバー](https://azisaba.dev)から依頼ができます。

このModは現在、以下の制限があります:
- 英語は一部のみ対応しています。クライアント側は翻訳されていますが、サーバー側は翻訳されていないため、コマンドの結果が日本語になります。
- ギルドの作成はまだサポートされていません。デフォルトのAPIホストを使用している場合、`mc.azisaba.net`に接続して`/guild create <name>`でギルドを作成できます。

## Fabric

### 26.4

- 必須 — [Fabric API](https://modrinth.com/mod/fabric-api) と [YetAnotherConfigLib](https://modrinth.com/mod/yacl)
- 任意 — 設定画面を開くための [Mod Menu](https://modrinth.com/mod/modmenu)

### 1.21.11、26.1.2、26.2～26.3

#### 必須Mod

- [fabric-api](https://modrinth.com/mod/fabric-api)
- [Cloth Config API](https://modrinth.com/mod/cloth-config)

#### 任意だけど推奨Mod

- [Mod Menu](https://modrinth.com/mod/modmenu)

### 1.19.4 - 1.21.8

#### 必須Mod

- [fabric-api](https://modrinth.com/mod/fabric-api)
- [owo-lib](https://modrinth.com/mod/owo-lib/version/0.11.3+1.20.2)

#### 任意だけど推奨Mod

- [Mod Menu](https://modrinth.com/mod/modmenu)

### 1.18.2 and below

#### 必須Mod

- [fabric-api](https://modrinth.com/mod/fabric-api)
- [Mod Menu](https://modrinth.com/mod/modmenu)

### Forge 1.15.2

#### 必須Mod

ありません。`/interchatconfig`で設定画面が開けます。

### 使い方

- まず最初にAPIキーを入手します。デフォルトでは、`mc.azisaba.net`に接続して`/apikey`を実行する必要があります。
- Mod Menuが入っている場合、Modリストから設定画面が開けます。入っていない場合は`/reconnectinterchat <APIキー>`でAPIキーの設定、保存、接続が可能です。
- `/cgs <ギルド> [メッセージ]`でギルドの選択、もしくはメッセージがある場合はメッセージを送信します。
- `/cg <メッセージ>`で選択したギルドにメッセージを送信します。
- `コマンドなしでチャット`設定がオンの場合は、デフォルトのチャットがギルドチャットになります。`!`を先頭に付けると一時的に無効化できます。

## Building

`./gradlew build`

For a Fabric jar, you know what to do.

For a Forge jar, you need to use `-srg` jar when you put it in your mods folder.

## Links

- [InterChat](https://github.com/AzisabaNetwork/InterChat) – Server-side plugin for Spigot, Paper and Velocity.
- [api](https://github.com/AzisabaNetwork/api/tree/ktor/server/src/main/kotlin/net/azisaba/api/server/interchat) – WebSocket-based API which actually powers InterChatMod.
- [GuildChatDiscord](https://github.com/AzisabaNetwork/GuildChatDiscord) – Discord Bot for InterChat.
