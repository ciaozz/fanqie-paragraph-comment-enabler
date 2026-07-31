# 番茄段评开启工具

## 原理

模块仅在 `com.dragon.read` 进程加载。

它在运行时开启番茄小说的段评设置与相关能力：

1. 将番茄小说的三个平板配置 Provider 返回值改为 `true`。
2. 放开阅读器评论模块、评论设置入口以及两种段评能力。

段评相关的关键判断如下：

- `com.dragon.read.social.reader.a.j(String)`：是否创建段评模块。
- `com.dragon.read.social.reader.a.g(String)`：是否提供评论设置入口。
- `com.dragon.community.impl.reader.f1.z(String)`：是否支持“显示段评气泡”。
- `com.dragon.community.impl.reader.f1.v(String)`：是否支持“显示神评论与作者段评”。

模块只改这些方法的运行时返回值，不修改或重新签名番茄小说 APK。

## 主要文件

- `src/local/codex/fanqietablet/MainHook.java`：全部 Hook 逻辑。
- `AndroidManifest.xml`：模块清单。
- `assets/xposed_init`：Xposed 入口。
- `build.sh`：编译、打包与签名脚本。
- `verify_module.sh`：检查成品是否包含预期 Hook。
- `stubs/`：编译所需的最小 Xposed API 桩代码。

## 构建

需要 JDK 17、Android SDK Platform 36 和 Build Tools 36.0.0。设置 `ANDROID_SDK_ROOT` 后运行：

```sh
./build.sh
```

APK 默认生成到 `dist/`。首次构建会在被 Git 忽略的 `.signing/` 中生成本地签名密钥；也可以通过 `SIGNING_KEYSTORE` 等环境变量提供自己的签名配置。

模块包名为 `local.codex.fanqietablet`。保留这个内部包名是为了兼容早期版本并支持直接覆盖升级。

## 安装

从 GitHub Releases 下载 APK，在 Xposed/LSPosed/Vector 中启用模块，并将作用域设置为番茄小说 `com.dragon.read`。强制停止并重新打开番茄小说后生效。
