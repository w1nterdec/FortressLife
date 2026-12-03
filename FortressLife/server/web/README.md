# 筑基人生 · 森林（Web 前端）

`server/web/` 是 FortressLife 后端的浏览器前端 —— 也就是 README 里「What's left」第 3 条说的
**Grove forest view**。零依赖、无构建步骤，直接由 Caddy 作为静态文件托管，同源调用 `/api`。

它不替代 Android App，也不改变 App 的「零联网 / 零账号」红线：这是一个可选的伴侣页面，
用你自己的账号看服务器上的存档、六棵树和每日任务。

## 它做了什么

- **森林首页**：六棵树（睡眠 / 力量 / 营养 / 皮肤 / 心理 / 体态），按 `grove.trees` 的
  `stage` 与 `health` 绘制幼苗 / 小树 / 生长中 / 繁茂 / 需照顾五种形态；点击任意一棵树看详情。
  顶部是平均健康度与石头数，下面是六张分区卡（健康条 + 红黄绿灯 + 连续天数）。
- **任务**：按分区列出的 BASELINE / ADVANCED 任务，可完成（`POST /game/task/complete`），
  红灯未确认时按后端规则整体锁定并给出提示。
- **建议**：`GET /suggestions` 的个性化建议卡，可「采纳 / 先不用」提交反馈。
- **账本**：`GET /game/ledger` 的石头与侵蚀流水。
- **设置**：通知开关（`/notifications/settings`）、导出存档 / 导出全部备份、导入存档、
  服务器地址、退出与删除账号。
- **导入存档**：在 App 里「导出备份」拿到 JSON，上传即可在网页上看到你的森林；
  已有存档时会提示「覆盖为版本 N+1」。

## 目录

```
server/web/
├── index.html          # 应用骨架（登录、五个视图、树详情、确认框）
├── assets/
│   ├── style.css       # 全部样式（浅色/深色、响应式、无障碍焦点、减少动效）
│   └── app.js          # 零依赖 ES module：API 客户端 + 渲染 + 交互
└── README.md
```

没有 node_modules、没有打包器、没有 CDN 依赖。字体使用系统字体栈
（PingFang SC / 微软雅黑 / Noto Sans SC）。

## 本地开发

需要两个进程：后端 API 和静态文件服务。

```bash
# 1) 后端（SQLite 快速跑通，见 ../README.md 的 dev 路径）
cd server/api
DATABASE_URL=sqlite:///./dev.db JWT_SECRET=dev-secret \
  CORS_ORIGINS=http://127.0.0.1:8090 \
  uvicorn app.main:app --port 8000
python scripts/seed_dev.py   # dev@example.com / dev-password-123

# 2) 前端静态服务
cd server/web
python3 -m http.server 8090 --bind 127.0.0.1
```

打开 <http://127.0.0.1:8090/>。前端在 8090 端口时会自动把 API 指向 `http://<host>:8000`；
`CORS_ORIGINS` 只用于这种跨端口开发，开发环境下留空时 API 会自动放行 127.0.0.1 / localhost
的 3000 / 5173 / 5500 / 8080 / 8081 / 8090 全部端口；**生产环境留空**（同源 `/api`，由 Caddy 反代）。

curl 示例有两条等价路径：同源走 `http://127.0.0.1:8080/api/<path>`（Caddy 去掉 `/api` 前缀后转给
`api:8000`），本地跨端口直连走 `http://127.0.0.1:8000/<path>`（需 CORS）。FastAPI 内部路由本身**不带**
`/api` 前缀，两种写法到达同一个端点。

## 生产部署（Docker Compose + Caddy）

`infra/caddy/Caddyfile` 已配置为：`/api/*` 反向代理到 `api:8000`，其余请求落到
`/srv/web` 静态文件（SPA 回退到 `index.html`）。Compose 里 Caddy 只挂载
`./web:/srv/web:ro`，对外仍然只有 Caddy 的 80/443。

```bash
cd server
cp .env.example .env      # 填 JWT_SECRET / POSTGRES_PASSWORD / ADMIN_EMAILS
./infra/deploy/local-up.sh
curl http://127.0.0.1:8080/api/health
```

同一个域名下直接访问即可，无需配置 CORS。

## 用到的接口

| 用途 | 接口 |
|---|---|
| 登录 / 注册 / 续期 | `POST /auth/login`、`/auth/register`、`/auth/refresh`、`GET /auth/me` |
| 同步状态 / 拉取 / 推送 | `GET /sync/status`、`GET /sync/pull`、`POST /sync/push` |
| 森林 + 任务 + 钱包 | `GET /game/state`（`grove.trees` / `zones` / `tasks_today` / `wallet`） |
| 完成任务 / 结算 | `POST /game/task/complete`、`POST /game/daily/settle` |
| 账本 | `GET /game/ledger` |
| 建议 | `GET /suggestions`、`POST /suggestions/feedback` |
| 通知 | `GET/PATCH /notifications/settings` |
| 内容版本 | `GET /content/version` |
| 备份 / 导出 / 删除 | `GET /me/backup`、`DELETE /me` |

## 设计取向

跟随 owner 定的方向（Finch / Forest 式温柔陪伴）：

- 树不会「死」，`withered` 只表示「需要照顾」，浇一天水就开始回绿；
- 不用红叉、不扣分、没有排行榜，错误提示也是陈述事实；
- 红灯分区的文案明确说「打卡不是解除红灯的方式」；
- 支持 `prefers-reduced-motion`（关闭摇晃与云朵漂移）、`prefers-color-scheme: dark`、
  键盘焦点环、`aria-label` / `role` 与跳过导航链接。

## 已知限制

- 首次打开需要已有存档；没有存档时引导先上传 App 导出的 JSON。
- 推送通知只有后端日志 provider（无真实 FCM），所以设置页只改偏好，不会真的发推送。
- 未做 Service Worker / 离线缓存：这是一个在线页面，与 App 的离线能力无关。
