# 不装 Android Studio，在线生成 APK

本项目已配置好 **GitHub Actions 云端编译**：你把源码传到 GitHub，云端自动下载 JDK / Gradle / Android SDK 并编译，最后把 APK 给你下载。**全程不需要在自己的电脑上安装任何 Android 开发工具**。

> 公开仓库完全免费；私有仓库每月也有 2000 分钟免费额度，编译一次约 2–5 分钟。

**为什么这个方案可行**：GitHub 的云端构建机（ubuntu-latest）已经预装了 JDK、Gradle 运行环境和 **Android SDK Platform 34 + Build-tools 34.0.0**，正好匹配本项目的配置。我已核对过官方环境清单，并且项目里的 `gradlew` 启动脚本和 Gradle Wrapper 都已补齐，所以上传后直接就能编译。

---

## 一、准备一个 GitHub 账号

1. 打开 <https://github.com/signup>
2. 用邮箱注册，验证邮箱。
3. 登录 GitHub。

---

## 二、新建仓库

1. 打开 <https://github.com/new>
2. **Repository name** 随便填，例如 `lux-sound-meter`
3. 选择 **Public**（推荐，免费且不限时长）
4. **不要**勾选 “Add a README file”、`.gitignore`、`license`
5. 点 **Create repository**

---

## 三、上传项目文件

1. 在电脑上打开 `LuxSoundMeter` 文件夹（就是含 `app`、`gradle`、`README.md` 的那一层）。
2. `Ctrl + A` 全选里面的**所有内容**（注意：是选文件夹里面的东西，不要把 `LuxSoundMeter` 这个外层文件夹整个拖进去）。
3. 在刚创建的 GitHub 仓库页面，点击 **uploading an existing file**。
4. 把选中的文件拖到上传区域，等待上传完成。
5. 滚动到页面底部，点 **Commit changes**。

> `.github` 是隐藏文件夹，Windows 默认不选不显示，大概率没上传成功——没关系，下一步手动创建它。

---

## 四、创建构建脚本（关键一步）

1. 在仓库页面点 **Add file → Create new file**。
2. 在文件名框里输入（完整复制，包括中间的斜杠）：

   ```
   .github/workflows/build-apk.yml
   ```

   GitHub 会自动创建 `.github` 和 `workflows` 两个文件夹。

3. 在下面的内容框里粘贴：

   ```yaml
   name: Build Android APK

   on:
     push:
       branches: [main, master]
     workflow_dispatch:

   jobs:
     build:
       runs-on: ubuntu-latest

       steps:
         - name: Checkout source
           uses: actions/checkout@v4

         - name: Set up JDK 17
           uses: actions/setup-java@v4
           with:
             java-version: '17'
             distribution: 'temurin'

         - name: Make gradlew executable
           run: chmod +x ./gradlew

         - name: Build debug APK
           run: ./gradlew assembleDebug --no-daemon --stacktrace

         - name: Upload APK artifact
           uses: actions/upload-artifact@v4
           with:
             name: LuxSoundMeter-debug-apk
             path: app/build/outputs/apk/debug/app-debug.apk
             retention-days: 30
   ```

4. 点 **Commit new file**。

---

## 五、等待编译并下载 APK

1. 因为刚刚提交了文件，构建会**自动开始**。点仓库顶部的 **Actions** 标签页查看。
2. 找到最新的 workflow run（名字叫 `Build Android APK`），点进去。
3. 等它跑完（绿灯 ✔，约 2–5 分钟）。如果卡在队列中，稍等一会。
4. 在 run 页面最下方 **Artifacts** 区域，点击 **`LuxSoundMeter-debug-apk`** 下载 ZIP。
5. 解压 ZIP，得到 `app-debug.apk`。

以后想重新构建：进 Actions 页面 → 选 `Build Android APK` → 点 **Run workflow** → **Run workflow**。

---

## 六、安装到手机

1. 把 `app-debug.apk` 传到安卓手机（微信/QQ 传文件、数据线、网盘都行）。
2. 在手机上点开 APK，系统提示时选择「允许安装未知来源应用」。
3. 安装完成，打开「感知仪表」。
4. 首次打开会请求**麦克风**和**通知**权限，请点允许。

---

## 常见问题

**Q：构建失败（红叉）怎么办？**
点进失败的 run，再点红色的 `build` 任务，展开报错的步骤看日志。把报错信息发给我，我帮你改代码。

**Q：Artifacts 里没有 APK？**
说明 `assembleDebug` 那一步失败了。同样是看日志。

**Q：下载的 APK 打不开 / 提示解析失败？**
确认下载的是 ZIP 里的 `app-debug.apk`，不要直接装 ZIP。

**Q：GitHub 网页打不开或很慢？**
国内网络偶尔会有这种情况。可以试试手机热点，或用 API 方式上传。另一个国内替代是用 **Gitee Go**（<https://gitee.com> → 仓库 → 流水线），配置方式类似，但免费额度规则不同。

**Q：不想注册 GitHub？**
还有两个云 IDE 方案，但需要手动敲命令：
- **GitHub Codespaces**（<https://github.com/codespaces>）：免费额度每月 120 核时，打开后按下面命令编译。
- **Gitpod**（<https://gitpod.io>）：类似。

  进入云 IDE 终端后执行：

  ```bash
  chmod +x ./gradlew
  ./gradlew assembleDebug
  ```

  产物在 `app/build/outputs/apk/debug/app-debug.apk`，右键下载即可。

---

## 备注

- Debug 版 APK 自带调试签名，**可以直接安装**，不需要你自己申请签名证书。
- 如果以后要上架应用商店，才需要配置正式签名和 AAB 格式，到时候再说。
- 应用本身不联网、不上传数据，所有测量数据只存在你的手机里。
