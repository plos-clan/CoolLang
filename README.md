# CoolLang

一款无广告、无账号的纯本地多语言学习客户端。

## 预览

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="19%" alt="背词卡片" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="19%" alt="分级阅读" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="19%" alt="词书列表" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="19%" alt="词典解析" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="19%" alt="学习统计" />
</p>

## 功能

- 内置离线词库与分级短文，支持导入语言包扩展语种
- 基于 FSRS v7 算法安排复习时间，已掌握的词可直接标为熟知跳过
- 单词卡片串联词根与同族派生词，提供音标、常见搭配与双语例句
- 阅读时自动还原词形变化并标记生词，点词可查释义与语法解析，支持逐句或连续朗读
- 支持自建词书，可从阅读短文或粘贴的外文中提取生词加入学习
- 提供学习进度统计、TTS 语音引擎切换、学习记录导入导出备份与深色模式

## 下载

<p>
  <a href="https://github.com/plos-clan/CoolLang/releases"><img src="https://raw.githubusercontent.com/Kunzisoft/Github-badge/main/get-it-on-github.png" alt="Get it on GitHub" height="80" /></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/plos-clan/CoolLang"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="80" /></a>
</p>

- 系统要求：Android 8.0（API 26）及以上
- SHA-256 Fingerprint: `28:51:C2:B3:2B:28:A5:0F:02:A8:D3:C1:93:A6:35:2E:A2:C7:E8:E8:AB:4F:97:07:8A:54:61:F8:3F:6F:B9:03`

## Build

Requires JDK 21 and Android SDK 37.

```bash
git clone https://github.com/plos-clan/CoolLang.git
cd CoolLang
./gradlew assembleDebug
```

The debug APK is generated in `app/build/outputs/apk/debug/`.

## Acknowledgments

- [Jetpack Compose](https://developer.android.com/compose)：Android 声明式 UI 框架
- [FSRS](https://github.com/open-spaced-repetition/fsrs-rs)：间隔重复记忆调度算法

## License

Source code is licensed under the [MIT License](LICENSE).

Built-in language packs are derived from the following open-source projects under their respective licenses:

- [Leipzig Corpora](https://corpora.uni-leipzig.de/): [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)
- [Wiktionary](https://www.wiktionary.org/): [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)
- [OpenRussian](https://github.com/Badestrand/russian-dictionary): [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)
- [Tatoeba](https://tatoeba.org/) and [OPUS](https://opus.nlpl.eu/): [CC BY 2.0 FR](https://creativecommons.org/licenses/by/2.0/fr/)
- [ECDICT](https://github.com/skywind3000/ECDICT) and [FrequencyWords](https://github.com/hermitdave/FrequencyWords): MIT License
