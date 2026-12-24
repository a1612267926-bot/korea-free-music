# 免费听歌 Korea Free Music

一个可以在韩国免费听歌的安卓 App，使用合法免费音源：

- [Audius](https://audius.co)：免费独立音乐，支持热门榜单与搜索
- [SomaFM](https://somafm.com)：免费网络电台

功能：热门歌曲、搜索、电台频道、收藏（长按歌曲）、播放/暂停、上一首/下一首、进度拖动。

## 下载安装

到本仓库的 Releases 页面下载 `KoreaFreeMusic.apk`，传到安卓手机后点击安装（需要允许“安装未知应用”）。

## 构建

GitHub Actions 会在每次推送到 `main` 分支时自动打包 APK 并发布到 Release `v1.0.0`。
本地构建需要 JDK 17、Android SDK 34 和 Gradle 8.7：

```bash
gradle assembleDebug
```
