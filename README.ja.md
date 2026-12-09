# InterChatMod

[English](https://github.com/AzisabaNetwork/InterChatMod/blob/main/README.md) | 日本語

---

サーバーをまたいだチャットができるMod

## ⚠️ とても重要

Minecraft アカウントの連携後に InterChat API へ HTTPS と WSS で接続します。

### Minecraft アカウント連携

1. ゲーム内で `/interchataccount` を実行します。
2. 「Minecraft アカウントを連携」を選び、接続先を確認して同意します。起動中の Minecraft アカウントで本人確認します。

既定の接続先は API が `interchat-api.azisaba.net`、本人確認用 Velocity が `interchat-verify.azisaba.net` です。独自の API を利用する場合は、設定で API ホストと対応する本人確認サーバーの両方を指定します。

次回起動時は `config/interchat-sessions/` に保存した更新トークンでセッションを再開します。同じ画面の「連携を解除」でサーバー上のセッションを失効させられます。

Fabric 1.16.5 は既定の InterChat API に接続するとき、Java 8 の信頼済み CA に同梱の GTS Root R4 を加えた信頼ストアを使用します。

ギルドに送信されたメッセージは、悪用を防ぐためログに記録されます。
詳しくは、[プライバシーポリシー](https://www.azisaba.net/privacy-policy/) ([英語訳](https://gist.github.com/acrylic-style/262d36c861678f31f104da87393fee61))をお読みください。

メッセージデータの取得などを行われたくない場合は、このModを使用しない、もしくはAPIホストを設定で書き換えてください。

メッセージの削除は[azisaba.devのDiscordサーバー](https://azisaba.dev)から依頼ができます。

翻訳に対応した InterChat サーバーに接続すると、コマンドの結果や通知は Minecraft の言語設定に従って表示されます。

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

### 1.16.5、1.17.1、1.18.2

#### 必須Mod

- [fabric-api](https://modrinth.com/mod/fabric-api)
- [Mod Menu](https://modrinth.com/mod/modmenu)

## Forge と NeoForge

- Forge は Minecraft 1.20.1 に対応します。
- NeoForge は Minecraft 1.21.1、26.2、26.3、26.4 に対応します。
- Mods 一覧の InterChat の設定ボタンからアカウント画面を開けます。

## 使い方

- `/interchataccount` から連携・解除と設定を開けます。Fabric 版では Mod Menu からもアカウント画面を開けます。
- `/reconnectinterchat` で連携済みアカウントを使って再接続します。
- `/cgs <ギルド> [メッセージ]`でギルドの選択、もしくはメッセージがある場合はメッセージを送信します。
- `/cguild create <名前>`でギルドを作成し、選択します。ギルド作成に対応した InterChat サーバーが必要です。
- `/cguild delete`で選択中のギルド名を確認し、承認すると削除します。ギルドのオーナーのみ実行できます。
- `/cg <メッセージ>`で選択したギルドにメッセージを送信します。
- `コマンドなしでチャット`設定がオンの場合は、デフォルトのチャットがギルドチャットになります。`!`を先頭に付けると一時的に無効化できます。

## Building

`./gradlew build`

## Links

- [InterChat](https://github.com/AzisabaNetwork/InterChat) – Server-side plugin for Spigot, Paper and Velocity.
- [InterChatServer](https://github.com/AzisabaNetwork/InterChatServer) – InterChatMod の HTTP・WebSocket API。
- [GuildChatDiscord](https://github.com/AzisabaNetwork/GuildChatDiscord) – Discord Bot for InterChat.
