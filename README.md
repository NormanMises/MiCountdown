<div align="center">

<img src="artwork/micountdown-icon.png" width="96" alt="图标">

# 最近倒数日

把小米日历里最近的倒数日放到桌面。

[下载 APK](https://github.com/NormanMises/MiCountdown/releases/latest)

<img src="docs/widget-preview.png" width="720" alt="浅色与深色模式下的小部件">

</div>

## 安装

需要 Android 8.0 以上。

1. 安装 APK，打开后授权日历，选「始终允许」。
2. 点「添加到桌面」。如果桌面不支持，就双指捏合桌面，在「小部件 → 搜索 → 安卓小部件」里找到「最近倒数日」。

## 常见问题

**小部件不更新**

日历权限选成了「仅在使用中允许」。在系统设置里把它改成「始终允许」，再打开一次应用。

**小部件列表里找不到**

小米的卡片列表需要审核上架，本应用在「安卓小部件」里。

**其他手机能用吗**

能装，但只读取小米日历的倒数日。

**联网做什么**

只向 GitHub 查询新版本。

## 开发

需要 JDK 17、Gradle 8.9 和 Android SDK 35。

```bash
gradle :app:assembleDebug
```

发版：修改 `app/build.gradle` 里的 `versionCode` 和 `versionName`，推到 `main`，Actions 会自动签名、打标签并发布。签名密钥在 Secret `ANDROID_SIGNING_KEYSTORE_B64` 里。

倒数日是 `hasExtendedProperties=9` 的日程，目标日期和重复方式存在扩展属性 `key_countdown_info` 里。每月或每年重复时，没有对应日期的月份或年份会跳过。

## 许可证

[MIT](LICENSE)
