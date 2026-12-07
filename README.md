<p align="center">
  <img src="docs/screenshots/banner.png" alt="Practice Projects" width="100%">
</p>

<h1 align="center">Practice Projects</h1>

<p align="center">
  前后端练手项目合集 · 一个仓库看三种技术栈
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Vue-2.x-4FC08D?logo=vuedotjs&logoColor=white" alt="Vue 2">
  <img src="https://img.shields.io/badge/JavaFX-%E6%A1%8C%E9%9D%A2-E0A13C" alt="JavaFX">
  <img src="https://img.shields.io/badge/Spring%20%2B%20MyBatis-MMALL-6DB33F?logo=spring&logoColor=white" alt="Spring + MyBatis">
  <img src="https://img.shields.io/badge/%E5%AD%90%E9%A1%B9%E7%9B%AE-3-6B5BD2" alt="3 个子项目">
</p>

## 一、这是什么

这里收纳了我在不同阶段写的前后端练手项目。原仓库 `F-Projects` 与 `B-Projects` 已合并到这里，两边的提交历史都保留。

- **前端**：Vue 2 仿饿了么移动端
- **桌面**：JavaFX 计算器
- **后端**：Spring + MyBatis 电子商城

三个项目彼此独立，按需进入对应目录运行。

## 二、子项目一览

| 项目 | 技术栈 | 类型 | 入口 |
|---|---|---|---|
| [ele](frontend/ele) | Vue 2 + ES6 + Webpack | 移动端 Web | `frontend/ele` |
| [Calculator-JavaFX](backend/Calculator-JavaFX) | JavaFX | 桌面应用 | `backend/Calculator-JavaFX` |
| [Electronic-Mall-Platform](backend/Electronic-Mall-Platform) | Java + Spring + MyBatis | Java Web | `backend/Electronic-Mall-Platform` |

## 三、界面

<p align="center">
  <img src="docs/screenshots/ele.png" alt="ele 仿饿了么" width="88%">
  <br>
  <sub>ele · Vue 2 仿饿了么（移动端 Web）</sub>
</p>

<p align="center">
  <img src="docs/screenshots/calculator.png" alt="JavaFX 计算器" width="34%">
  <br>
  <sub>Calculator · JavaFX 桌面计算器</sub>
</p>

## 四、运行方式

### ele

```bash
cd frontend/ele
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

## 五、目录结构

```
Practice-Projects/
├── frontend/
│   └── ele/                         Vue 2 仿饿了么
│       ├── src/
│       ├── build/
│       └── package.json
├── backend/
│   ├── Calculator-JavaFX/           JavaFX 计算器
│   │   ├── src/
│   │   └── images/
│   └── Electronic-Mall-Platform/    Spring + MyBatis 商城
│       ├── src/
│       └── pom.xml
└── docs/screenshots/                README 展示图
```

## 六、说明

- 这些项目以学习和练习为主，不追求生产级完整度
- `ele` 的图片与文案仅用于仿写练习，版权归原平台所有
- 各子项目的依赖版本停留在编写时的状态，重新运行前建议先升级依赖

---

<p align="center">
  <sub>练手不是目的，把学到的东西留下来才是 —— © Lrtwjhs</sub>
</p>
