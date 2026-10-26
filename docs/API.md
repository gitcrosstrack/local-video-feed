# API v1 协议

机器可读定义见 `openapi.json`。所有时间为整数毫秒；服务端时间字符串为 UTC RFC3339。所有错误为 `{"error":"stable_code"}`，不含真实媒体路径。

认证：配置 tokenHash 时所有端点要求 `Authorization: Bearer <token>`，或 HTTP Basic (`lvf:<token>`)；二者校验同一 SHA-256。原生写请求可省略 Origin，浏览器写请求必须与请求主机和协议完全同源。未启用 CORS。

- `GET /health`：版本、架构、启动时间、可用索引数、排队/运行扫描数和活跃流。
- `GET /sources`：来源 ID/名称/状态/最近扫描/错误码，绝不返回 rootPath。
- `POST /sources/{id}/scan`：202，`queued` 或 `already_scanning`，请求断开不取消后台扫描。
- `GET /feed?limit=25&cursor=...`：`items` 和 `nextCursor`（空串表示结束）。limit 1..100。首次请求建立 24 小时有效的固定顺序快照，最多保留 32 会话，每会话最多 10000 片段。被淘汰/过期游标返回 410，客户端需刷新。媒体变动不会改变已有分页位置，但下线/隐藏/边界失效项会被跳过。
- `GET /assets/{id}`：媒体元数据、轨道和 Asset 级状态。内嵌轨道 ID 为 ffprobe 索引，仅用于展示；Android 选择轨道使用 VLC 自己返回的 ID。外挂轨道 kind=`external`。
- `GET|HEAD /assets/{id}/stream`：原文件、单段 Range、ETag/Last-Modified、If-None-Match/If-Range。GET multipart 和无效 Range 返回 416；HEAD 按 HTTP 语义忽略 Range。文件不可用返回 404，达到并发上限 503，Range 限流 429 + Retry-After。全局桶容量 120、每秒补充 8；并发流默认 4。
- `GET|HEAD /assets/{id}/subtitles/{trackId}`：仅能读取已索引的同目录外挂字幕。
- `PUT /assets/{id}/progress`：`{"positionMs":12345,"completed":false}`，positionMs 必填且非负，已知时长时不得超过时长。completed 默认 false。以最后到达服务端的写入为准。
- `PUT /assets/{id}/like|favorite|hidden`：`{"value":true}`，布尔必填。状态按 Asset 共享，幂等设置。
- `GET /favorites|history|hidden?limit=25&offset=0`：`items` 为完整 Asset，`nextOffset=0` 表示结束。收藏和不喜欢列表按状态更新倒序，历史按最后播放倒序。三个列表使用 offset；游标稳定性仅承诺 Feed。`hidden` 返回全部已屏蔽视频，包括暂时离线的项目；通过 `PUT /assets/{id}/hidden {"value":false}` 恢复推荐。
- `PUT /segments/{id}/exposure`：`{"completed":true}`，片段完整播放后调用，新 Feed 会话在 24 小时内排除已完成条目。已有快照不改变顺序。

上文路径均加 `/api/v1` 前缀。写入失败返回 503，客户端应明确报告，当前 Android 无离线重试队列。

## Feed MVP 规划规则与限制

每个新会话从每部视频的全部合格片段中随机抽取最多 3 段（不是固定从片头开始），总候选最多 10000 段。候选片段随机穿插，并为尾部保留交替位置，尽量避免同一视频相邻。仅有一部视频或候选数量无法交替时，允许相邻同视频。刷新创建新顺序，既有游标保存原顺序，不会在翻页时重新随机。

隐藏偏好作用于整部 Asset：全部片段都排除，新会话和已有游标均即时过滤；Android 同时移除已预加载的同 Asset 条目。取消点赞不等于不喜欢，不影响分发。`hidden=false` 后，该视频重新参与后续新 Feed；24 小时已完成曝光过滤仍然生效。该版本没有学习型推荐、内容标签或相似视频过滤。

来源不可达时保留 catalog 与用户状态，但新 Feed 跳过 offline/disabled 来源。探测失败记录资产、时长为 0，不进入 Feed；下次扫描重试。目录枚举不完整时不会做缺失清理。媒体更名视为新 Asset，暂不做内容指纹匹配迁移。

## 持久化与迁移

SQLite WAL、外键开启，单连接串行化短事务。`PRAGMA user_version=1` 对应 `server/internal/lvf/migrations/001_init.sql`，迁移与版本更新同一事务。较新数据库版本拒绝启动。后续升级必须增加迁移文件并升级迁移执行器，不得直接修改已发布的 v1 schema。

媒体配置不允许复用已有 ID 指向另一目录。禁用来源不删除旧索引；用户状态只随显式数据库备份迁移。缓存/日志不包含令牌或私密路径。Feed 快照空间有界，扫描按 128 条目录项分批、FFprobe 并发 1。大目录中外挂字幕匹配会增加目录读取成本，后续可增加持久旁路索引。
