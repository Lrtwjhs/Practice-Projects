<p align="center">
  <img src="docs/screenshots/banner.png?v=7c4281cb" alt="Practice Projects" width="100%">
</p>

<h1 align="center">Practice Projects</h1>

<p align="center">
  前后端练手项目合集 · 一个仓库看三种技术栈
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Vue-2.x-4FC08D?logo=vuedotjs&logoColor=white" alt="Vue 2">
  <img src="https://img.shields.io/badge/JavaFX-%E6%A1%8C%E9%9D%A2-E0A13C" alt="JavaFX">
  <img src="https://img.shields.io/badge/Spring%20%2B%20MyBatis-MMALL-6DB33F?logo=spring&logoColor=white" alt="Spring + MyBatis">
  <img src="https://img.shields.io/badge/Android-API%2034-3DDC84?logo=android&logoColor=white" alt="Android">
</p>

## 一、这是什么

这里收纳了我在不同阶段写的前后端练手项目，每个项目彼此独立，按需进入对应目录运行。

## 二、子项目一览

| 项目 | 分区 | 技术栈 | 类型 |
|---|---|---|---|
| [Ele](frontend/Ele) | 前端 | Vue 2 + Webpack | 移动端 Web |
| [Calculator-JavaFX](backend/Calculator-JavaFX) | 后端 | JavaFX | 桌面应用 |
| [Electronic-Mall-Platform](backend/Electronic-Mall-Platform) | 后端 | Spring + MyBatis | Java Web |
| [Yunji-Weather](backend/Yunji-Weather) | 后端 | Java + Android | Android 应用 |

## 三、界面

<p align="center">
  <img src="docs/screenshots/ele.png" alt="Ele 仿饿了么" width="88%">
  <br>
  <sub>Ele · Vue 2 仿饿了么（移动端 Web）</sub>
</p>

<p align="center">
  <img src="docs/screenshots/calculator.png" alt="JavaFX 计算器" width="34%">
  <br>
  <sub>Calculator · JavaFX 桌面计算器</sub>
</p>

<p align="center">
  <img src="docs/screenshots/yunji.png" alt="云霁天气" width="34%">
  <br>
  <sub>Yunji-Weather · 云霁天气（Android）</sub>
</p>

<p align="center">
  <sub>Electronic-Mall-Platform 为服务端项目（Spring + MyBatis），本仓库内只含接口与业务代码，不含前端页面。</sub>
</p>

## 四、运行方式

### Ele

```bash
cd frontend/Ele
npm install
npm run dev      # http://localhost:8080
npm run build    # 生产构建
```

在线 Demo：[https://lrtwjhs.github.io/demo/ele](https://lrtwjhs.github.io/demo/ele)

### Calculator-JavaFX

用 IntelliJ IDEA 打开 `backend/Calculator-JavaFX`，配置 JavaFX SDK 后运行主类即可。

- 三角函数使用弧度制
- 界面设计参考 eCalc

### Electronic-Mall-Platform

标准 Maven 工程：

```bash
cd backend/Electronic-Mall-Platform
mvn clean package
```

数据库连接等配置在模块内的配置文件中调整。

### Yunji-Weather

apktool 工程，无 Gradle，通过脚本一键打包：

```powershell
cd backend/Yunji-Weather
powershell -File build.ps1                       # 沿用当前版本号
powershell -File build.ps1 -Version 3.0.7-beta   # 指定版本
```

脚本会同步 manifest、apktool.yml 与主页落款的版本号，然后依次执行 `apktool b` → `javac` → `d8` → 注 dex → `zipalign` → `apksigner`，产物默认落在 `build/` 下。

## 五、目录结构

```
Practice-Projects/
├── frontend/
│   └── Ele/                         Vue 2 仿饿了么
│       ├── src/
│       ├── build/
│       └── package.json
├── backend/
│   ├── Calculator-JavaFX/           JavaFX 计算器
│   │   ├── src/
│   │   └── images/
│   ├── Electronic-Mall-Platform/    Spring + MyBatis 商城
│   │   ├── src/
│   │   └── pom.xml
│   └── Yunji-Weather/               云霁天气（apktool 工程）
│       ├── src/
│       ├── res/
│       └── build.ps1
└── docs/screenshots/                README 展示图
```

## 六、说明

- 这些项目以学习和练习为主，不追求生产级完整度
- `Ele` 的图片与文案仅用于仿写练习，版权归原平台所有
- 各子项目的依赖版本停留在编写时的状态，重新运行前建议先升级依赖

---

<p align="center">
  <sub>练手不是目的，把学到的东西留下来才是 —— © Lrtwjhs</sub>
</p>
