# 注册页面

官方create-vue3.24.0 JavaScript/Router/Vitest模板，按共同架构固定版本。环境、构建、后端启动与测试见[仓库README](../README.md)。

加载 `scripts/dev-env.ps1` 后在本目录执行 `npm.cmd ci`、`npm.cmd run dev`；`/api`代理至 `http://127.0.0.1:8080`。交付使用 `scripts/app.ps1 -Action Build`统一打包。测试入口 `npm.cmd run test:unit`。

项目 `.npmrc`兼容npm10.9.7的固定Vitest图optional-peer解析器错误，不更改全局配置；失败、peer核对和实测见 `docs/verification/story-1-1.md`。