# Dinosaur

观看记录支持站内完播记账、独立观看日记和豆瓣 HAR 导入，手机版第三个 tab 提供时间轴，见 [观看记录说明](docs/watch-history.md)。

使用 Go 开发的自托管媒体服务器，功能目标参考 Jellyfin。目前已完成用户认证、Web 系统设置、媒体库后台扫描、电影与电视剧展示和浏览器播放。电视剧功能见 [使用说明](docs/television.md)，应用升级见 [APK 发布](docs/apk.md)。API 为项目自有协议。

电视端与手机端的模块、共享代码边界及构建方式见 [App 架构](docs/client-app-architecture.md)。

Android 手机和 Android TV 初版的扫码登录、局域网发现、电视配对及安装包构建见 [App 使用与开发](apps/README.md)。

## 启动

源码构建需要 Go 1.27 或更新版本、Node.js 20.19+（或 22.12+）及 npm。发布后的二进制不需要 Node.js。SQLite 使用纯 Go 驱动，无需 CGO；电影元数据读取和封面提取需要系统安装 `ffprobe` 与 `ffmpeg`。缺少工具时视频仍会以文件名进入列表，扫描状态会记录问题。

```sh
./build.sh
./bin/dinosaur
```

默认监听 `127.0.0.1:8096`，自动创建 `~/.cache/dinosaur/dinosaur.db` 并执行迁移。首次启动生成 `~/.cache/dinosaur/setup-token`，文件权限为 `0600`，日志只记录该文件路径。数据库与生成的数据目录也使用受限权限。账号、会话、媒体库、电影索引、扫描记录、封面和初始化令牌统一保存在该目录。相同用户从不同工作目录启动时使用同一份数据。

```sh
curl http://127.0.0.1:8096/health/live
curl http://127.0.0.1:8096/health/ready
```

`/health/live` 检查进程是否响应，`/health/ready` 检查数据库连接。`SIGINT` / `SIGTERM` 会触发优雅退出；监听端口占用或配置错误时返回非零退出码。

## Web 界面

浏览器打开 <http://127.0.0.1:8096>。首次访问显示管理员初始化页面，填写服务器 `~/.cache/dinosaur/setup-token` 文件中的令牌、用户名和密码；创建后进入登录页。登录成功后直接进入系统设置。

- **媒体库**：添加电影或电视剧媒体库，配置名称和服务器绝对目录路径；支持编辑、移除、类型筛选与名称搜索。目录必须存在且可读取；解析符号链接后，同一目录不能重复添加。添加或编辑媒体库后会自动扫描，扫描中暂时禁止编辑、移除该库。配置保存在 SQLite，服务重启后保留。移除不会修改或删除原始文件。
- **媒体库导航**：左侧按实际媒体库动态展示入口（例如电影、韩剧、动漫），点击后浏览对应媒体库，或从媒体库卡片点击“查看电影”；支持标题搜索、分页、封面和详情，侧栏直接切换媒体库。详情包含年份、时长、视频编码、分辨率、文件大小及音轨/字幕信息。支持播放、继续观看、从头播放和已看标记；管理员可以手动重新扫描。
- **播放诊断**：Web 播放自动记录每次视频流加载的实际分辨率、开始播放耗时、缓冲与卡顿、浏览器支持时的掉帧，以及可取得的 FFmpeg 转码速度。管理员可查看最近 100 条，包括可解析的片名、服务器绝对路径、源分辨率、编码、封装、文件大小、估算平均码率与播放方式说明。服务器最多保留 30 天，不记录登录凭据；旧记录不会补写片源信息。FFmpeg 速度受流速限制和网络回压影响，不等同于离线编码性能。换画质或拖动转码进度后重新加载视频流会开始新记录。
- **账户安全**：修改自己的密码，修改后所有会话失效并返回登录页；sidebar 底部可退出登录。
- **权限**：管理员管理媒体库；普通用户仅能查看名称和类型，不能看到服务器目录或操作配置。

界面使用 React + TypeScript + Vite，播放器使用固定版本的 Artplayer。`build.sh` 先执行锁定依赖安装、类型检查和前端构建，再由 Go 将 `web/dist/` 嵌入二进制；运行时无需 Node.js 或外部 CDN。适配桌面和手机屏幕。电影与电视剧扫描、展示和在线播放已经可用。电视剧按剧集和季度归集，支持单集进度、继续观看和自动播放下一集，详见 [电视剧说明](docs/television.md)。

## 创建管理员并登录

以下示例使用 curl 和 jq。用户名为 3–32 个 ASCII 字母、数字、点、下划线或连字符，首字符须为字母或数字；用户名统一转为小写。密码长度为 12–1024 字节。

```sh
# 首次初始化；管理员创建成功后，该入口永久拒绝再次初始化。
curl -sS http://127.0.0.1:8096/api/setup \
  -H 'Content-Type: application/json' \
  -H "X-Setup-Token: $(cat ~/.cache/dinosaur/setup-token)" \
  --data '{"username":"admin","password":"replace-this-example-password"}'

# 登录并将 Cookie 保存到本地文件；不要提交 Cookie 文件到版本控制。
umask 077
curl -sS -c /tmp/dinosaur-cookies.txt \
  http://127.0.0.1:8096/api/auth/login \
  -H 'Content-Type: application/json' \
  --data '{"username":"admin","password":"replace-this-example-password"}'

# 页面刷新后，可通过 me 接口重新取得 CSRF Token。
curl -sS -b /tmp/dinosaur-cookies.txt http://127.0.0.1:8096/api/auth/me
csrf_token=$(curl -sS -b /tmp/dinosaur-cookies.txt \
  http://127.0.0.1:8096/api/auth/me | jq -r .csrf_token)

curl -sS -b /tmp/dinosaur-cookies.txt \
  http://127.0.0.1:8096/api/admin/users \
  -H 'Content-Type: application/json' \
  -H "X-CSRF-Token: $csrf_token" \
  --data '{"username":"viewer","password":"replace-viewer-example-password","role":"user"}'

curl -sS -X POST -b /tmp/dinosaur-cookies.txt \
  http://127.0.0.1:8096/api/auth/logout \
  -H "X-CSRF-Token: $csrf_token"
```

默认不开放注册，管理员通过接口创建用户。初始化不会自动登录。初始化令牌在已有用户时失效，服务重启不会重新开放初始化。

## API

管理及查询接口返回 JSON，视频、封面和字幕返回相应媒体类型；JSON 错误格式为 `{"error":{"code":"unauthorized","message":"authentication required"}}`，响应带 `X-Request-ID` 和 `Cache-Control: no-store`。带请求体的接口要求 `Content-Type: application/json`，拒绝未知字段和超过 16 KiB 的请求体。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/health/live` | 进程存活检查，无需登录 |
| GET | `/health/ready` | 数据库就绪检查，无需登录 |
| GET | `/api/setup` | 查询是否完成初始化 |
| POST | `/api/setup` | 首次创建管理员；请求头 `X-Setup-Token`，请求体 `username`、`password` |
| POST | `/api/auth/login` | 用户名密码登录，返回用户、`csrf_token` 和 `expires_at`，设置 Cookie |
| GET | `/api/auth/me` | 查询当前用户及 `csrf_token` |
| POST | `/api/auth/logout` | 撤销当前 Session 并清除 Cookie |
| POST | `/api/auth/password` | 修改自己的密码；请求体 `current_password`、`new_password`，撤销自己的全部 Session |
| POST | `/api/admin/users` | 管理员创建用户；请求体 `username`、`password`、`role`；`role` 默认为 `user`，可选 `admin` |
| PATCH | `/api/admin/users/{id}` | 管理员禁用或启用用户；请求体 `{"disabled":true}`；禁用同时撤销该用户全部 Session |
| GET | `/api/libraries` | 登录用户查看媒体库名称与类型，普通用户不返回服务器目录 |
| GET | `/api/admin/libraries` | 管理员查询媒体库配置及目录可用状态 |
| POST | `/api/admin/libraries` | 添加媒体库；请求体 `name`、`type`（`movie` / `tv`）、`root_path` |
| PUT | `/api/admin/libraries/{id}` | 更新媒体库；请求体同上 |
| DELETE | `/api/admin/libraries/{id}` | 移除媒体库配置，保留原文件 |
| POST | `/api/admin/libraries/{id}/scan` | 启动后台媒体扫描，返回 202 和扫描任务；重复扫描返回 409 |
| GET | `/api/admin/libraries/{id}/scan` | 最近一次扫描的状态、总数、已处理数和问题数 |
| GET | `/api/media` | 电影列表；参数 `q`、`library_id`、`page`（默认 1）、`page_size`（默认 24，最多 100） |
| GET | `/api/media/{id}` | 电影详情，包含音轨、字幕轨与受鉴权保护的封面 URL |
| GET | `/api/media/{id}/poster` | 受登录保护的 JPEG 封面；不可用时返回 404 |
| GET | `/api/playback/{id}` | 播放信息：自动播放方案、视频地址、用户进度、音轨、内嵌/外挂字幕；可选 `audio`、`mode`、`quality`（auto/original/1080/720/480）、图片字幕 `subtitle`；`subtitle=auto` 返回自动选择结果 `selected_subtitle` |
| GET / HEAD | `/api/playback/{id}/stream` | 受鉴权的视频流；原文件支持 Range；兼容模式支持按 `start` 秒重新取流 |
| PUT | `/api/playback/{id}/progress` | 保存自己的进度；请求体 `position`（秒）或 `watched`（布尔） |
| GET | `/api/playback/continue` | 当前用户最近未看完的影片，最多 12 部 |
| GET | `/api/playback/{id}/subtitles/{subtitle}` | 读取外挂或内嵌文字字幕，统一返回 WebVTT；内嵌字幕支持 `start` 定位 |
| 任意 | `/api/admin/*` | 管理员权限边界，尚未实现的接口返回 501 |
| 任意 | `/api/media/*`、`/api/playback/*` | 登录权限边界，尚未实现的媒体、字幕与播放接口返回 501 |

除初始化和登录外，所有写操作都需要 Cookie 和 `X-CSRF-Token`。最后一个有效管理员不能被禁用。普通网页会话默认固定 90 天过期，不自动续期；过期会话在后续登录时清理。退出、改密和禁用后，原 Cookie 立即无法通过后续请求的认证；重启保留尚未过期的会话。

## 配置

参考 [.env.example](.env.example)。程序直接读取环境变量，不自动读取 `.env` 文件；可通过 shell 或进程管理工具注入配置。

| 变量 | 默认值 | 含义 |
| --- | --- | --- |
| `DINOSAUR_ADDR` | `127.0.0.1:8096` | 监听地址 |
| `DINOSAUR_DATA_DIR` | `~/.cache/dinosaur` | 数据目录 |
| `DINOSAUR_DATABASE_PATH` | `<数据目录>/dinosaur.db` | SQLite 文件路径，不支持内存数据库 |
| `DINOSAUR_FFMPEG_PATH` | `ffmpeg` | 封面提取与兼容播放的可执行文件路径 |
| `DINOSAUR_FFPROBE_PATH` | `ffprobe` | 媒体信息探测的可执行文件路径 |
| `DINOSAUR_SETUP_TOKEN` | 自动生成 | 可选初始化令牌，至少 32 字节 |
| `DINOSAUR_SESSION_TTL` | `2160h` | 普通网页会话固定有效期 |
| `DINOSAUR_REQUEST_TIMEOUT` | `15s` | 当前 JSON API 请求超时 |
| `DINOSAUR_SHUTDOWN_TIMEOUT` | `10s` | 优雅退出等待时间 |
| `DINOSAUR_COOKIE_SECURE` | `false` | 是否要求浏览器仅通过 HTTPS 发送 Cookie |
| `DINOSAUR_PUBLIC_URL` | 无 | 对外访问的完整 Origin，例如 `https://media.example.com`；不含路径 |

时长配置范围为 1 秒至 365 天。FFmpeg / ffprobe 配置必须非空；扫描时调用对应的可执行文件，失败会计入任务问题数。

HTTPS 部署时同时设置 `DINOSAUR_PUBLIC_URL=https://media.example.com` 和 `DINOSAUR_COOKIE_SECURE=true`。反向代理应保留 Host。未配置 Public URL 时，写请求的 Origin 由 Host 和 Cookie Secure 配置推导。不会信任客户端提交的 `X-Forwarded-For` 或 `X-Forwarded-Proto`；反向代理后所有请求将共享代理 IP 的限流额度，后续可增加受信代理配置。

## 认证实现

- 密码使用 Argon2id，独立随机盐 16 字节、输出 32 字节，参数 `m=65536 KiB,t=3,p=4`，随哈希一起存储。最多同时计算两次密码哈希，控制内存开销。参数参考 [Argon2 RFC 9106](https://www.rfc-editor.org/rfc/rfc9106.html#section-4)。
- Session 使用加密安全随机源生成 32 字节 Token；SQLite 只保存其 SHA-256 哈希，数据库不保存原始 Token。
- Cookie 使用 HttpOnly、SameSite=Lax，并根据部署配置 Secure；认证写操作验证 Session 派生的 CSRF Token。所有写请求拒绝不匹配的 Origin 和跨站 Fetch Metadata；登录和初始化额外要求 JSON，以阻止跨站表单提交。
- 登录失败统一返回相同消息，并对不存在的账号执行密码校验。登录限流为每个真实连接 IP 每 15 分钟 20 次、每个账号每 15 分钟 10 次，成功登录也计入额度。初始化每 IP 每 15 分钟 10 次；更改密码每用户每 15 分钟 5 次；创建用户每管理员每 15 分钟 20 次。限流状态驻留内存，重启清空，满额时返回 429 和 Retry-After。
- SQLite 启用外键、WAL 和 5 秒 busy timeout；当前单进程使用一个连接串行执行数据库操作，迁移和涉及撤销会话的更新均使用事务。配置依据 [SQLite PRAGMA 文档](https://sqlite.org/pragma.html)。
- 电影索引、元数据及受保护的封面接口已实现；播放流独立于 JSON API 超时，按每次写入刷新 30 秒连接写入期限，避免整部电影被普通接口超时截断。

## 开发与检查

```sh
make run    # 构建前端后启动 Go
make build  # React 构建 + Go 编译，输出 bin/dinosaur
make fmt
make check  # 前端类型检查/构建 + 250 行检查 + go vet + go test
make race   # 竞态检测，需要本机支持 CGO
```

测试覆盖并发初始化、SQLite 持久化及约束、认证与角色隔离、CSRF、请求来源、会话过期/撤销、密码修改、禁用用户、限流、请求超时和异常恢复。

目录：`cmd/dinosaur` 为启动入口，`internal/config` 为配置，`internal/store` 为迁移和持久化，`internal/auth` 为密码与令牌工具，`internal/server` 为 HTTP API。`internal/library` 定义媒体库和扫描任务模型，`internal/scanner` 调度后台扫描，`internal/media` 定义电影模型、读取媒体信息并生成封面，`ui/src` 按页面和功能组织 React 组件，`web` 嵌入前端构建产物。`internal/playback` 定义播放方案和观看记录规则，`internal/streaming` 适配 FFmpeg、内嵌与外挂字幕。

本次 Web 界面已通过真实 Chromium 验证：初始化、错误密码、登录、目录校验、重复目录、媒体库增改删、筛选搜索、刷新保留、手机布局、修改密码与退出。后端 `go vet` 与竞态测试通过。

## 系统设置与磁盘空间

管理员可在“系统设置”（`/settings/system`）查看每个已挂载本地分区的已用、可用空间和占用条，并手动刷新。接口为 `GET /api/admin/system/disks`；普通用户无法访问。

Linux 原生部署从挂载表及文件系统容量接口读取，不遍历媒体目录。同一分区的重复挂载、bind mount 只显示一次；Btrfs 子卷和多设备文件系统按共享文件系统去重。独立分区分别显示，内存盘、Loop/Snap 镜像、光盘、网络共享等非块设备挂载不计入。当前不展示 ZFS 存储池；非 Linux 系统会提示暂不支持。

“已用”按文件系统实际已分配空间计算，“可用”采用普通用户可写空间；保留块不会计入可用空间。占用条按已用与可用之和计算。部分磁盘读取失败时保留其他磁盘，并显示提示。

## 电影扫描与封面

新增、更新媒体库或手动点击“重新扫描”时，只扫描对应的媒体库。最多同时处理两个媒体库，同一库只允许一个扫描任务。任务状态持久化；重启只将排队和扫描中的旧任务标记为中断。单个 ffprobe 调用限制为 30 秒，封面提取限制为 20 秒。工具参数参考 [ffprobe 文档](https://www.ffmpeg.org/ffprobe.html)。

扫描递归识别 MKV、MP4、M4V、AVI、MOV、WebM、TS、M2TS、MPG、MPEG，跳过隐藏目录和符号链接。标题与年份先从文件名解析；扫描完成会通过独立后台任务识别未匹配的影片，优先使用已配置的 TMDB，再尝试 Bangumi。现有 `/home/grant/media` 的三部电影可用于实际验证。

未变更的视频复用元数据和缓存封面，重复扫描保持电影 ID。完整遍历成功后，将已移除文件标记为缺失并从列表隐藏；根目录不可访问或遍历失败时保留原索引。坏文件仍用文件名展示，详情提示元数据不完整，下次扫描重试。修改媒体库路径或类型会清除旧索引，保留源文件。

封面优先使用同名 `-poster.jpg`、`.jpg`、`.png`；对于子目录中的影片，还会查找 `poster.jpg`、`poster.png`、`folder.jpg`、`cover.jpg`。读取的图片必须在媒体根目录内，限制大小与像素数。没有可用图片时从正片前段提取截图，写入数据目录下的 `posters` 缓存。无法生成时界面显示默认封面。移除媒体不影响原始文件；当前版本暂不自动清理孤立封面缓存。

## 代码约定

[AGENTS.md](AGENTS.md) 规定源码单文件最多 250 行，领域模型与 HTTP、数据库适配层分开；前端按功能拆分。`python3 scripts/check_file_lines.py` 会检查 Go、JavaScript、CSS、HTML、SQL 和 Python 源码，`make check` 已包含该检查。

## 数据位置与迁移

默认目录为 `~/.cache/dinosaur/`，包含 `dinosaur.db`、SQLite 运行文件、`posters/` 和 `setup-token`。原始视频保留在媒体库配置指定的目录。`DINOSAUR_DATA_DIR` 可以覆盖整套数据的位置，`DINOSAUR_DATABASE_PATH` 仍可单独覆盖数据库位置；配置中的 `~` 不由程序展开，请使用绝对路径。

从旧版本的项目 `data/` 目录迁移时，先停止旧服务，确认目标目录不存在，再将整个目录移动到 `~/.cache/dinosaur/`，然后启动新版本。程序不会自动搜寻当前工作目录下的旧数据，也不会合并两套数据库。备份时停止服务并复制整个数据目录。

## 浏览器播放

界面使用固定左侧 sidebar 和右侧 content：导航始终保留，页面内容在右侧独立滚动，窄屏下左栏收为图标导航。

在电影详情点击“播放电影”；已有未看完进度时显示“继续观看”和“从头播放”。电影和剧集统一在主列表中按当前账号最近观看时间倒序展示，未观看的按片名排序；剧集按最近观看的可用单集计算，不单独展示“继续观看”区域。播放页位于 `/watch/{id}`，占满右侧 content；可以返回列表、使用左侧导航切换页面，或刷新后继续观看。离开播放页会保存进度并回收播放资源。播放器支持播放/暂停、绝对时间拖动、前后 10 秒、音量、静音、全屏、音轨和字幕选择。空格控制播放/暂停，左右方向键跳转；操作输入控件时保留控件自身的键盘行为。

自动选择以下方式：

- MP4/M4V 的 H.264 + AAC，或 WebM 的 VP8/VP9 + Opus/Vorbis：原文件直放，使用 HTTP Range 定位。
- 其他 H.264 视频（例如 MKV）：保留原视频画质，转封装为分片 MP4，并将所选音轨转换为双声道 AAC。
- 浏览器报告支持 HEVC MP4 时，保留 HEVC 视频并转封装为分片 MP4。播放失败时自动回退到兼容转码。
- 其他情况（包括浏览器未报告 HEVC 支持）：FFmpeg 软件转码为 H.264 + 双声道 AAC，自动模式默认最高 720p；可选择原分辨率、1080p、720p 或 480p，也可手动切换到兼容模式。指定分辨率会转码并保持宽高比，不放大低分辨率片源；切换保留播放位置、音轨与字幕。

兼容流通过 FFmpeg 分片 MP4 直接输出，不生成整部视频缓存；播放器拖动时使用新起点重新取流。转封装跳转可能落在临近关键帧。延迟开始的音轨会补充前段静音，保持时间轴对齐。实现依据 [FFmpeg 分片 MP4 文档](https://ffmpeg.org/ffmpeg-formats.html)。当前没有 HLS 自适应码率或硬件加速。

最多同时运行两个兼容播放任务，其他请求等待最多 5 秒后返回 503。启动等待上限为 20 秒，单条兼容流最长 6 小时；关闭播放器、跳转、切换音轨或浏览器断开时会回收进程。兼容播放暂停超过 15 秒会释放流，恢复播放时从暂停位置重新取流。需要 FFmpeg 支持 libx264 和 AAC 编码。

播放期间约每 10 秒保存一次进度，暂停、关闭和页面离开时也会尝试保存。进度与已看状态按用户隔离，重启后保留；观看达到影片 90% 时自动标记已看。手动标记未看会重置进度。

音轨默认优先原声：识别文件的原声标记和音轨标题中的“原声 / Original”，再匹配影片或剧集资料中的 `original_language`；解说、配音轨降低优先级。原始语言不等同于资料显示语言，也不固定选英语。无法确认时使用文件默认音轨，保留手动切换。旧索引在重新扫描时补充音轨标记，原始语言在刷新匹配资料后补充。

外挂字幕支持与视频同名的 `.vtt`、`.srt`，以及 `影片名.en.srt` 这样的语言后缀；仅读取媒体库目录内、UTF-8 编码、不超过 2 MiB 的文件。视频拖动后字幕时间轴会跟随偏移。内嵌 SRT/SubRip、ASS/SSA、WebVTT、MOV text 等文字字幕会按播放位置分段提取为 WebVTT，支持跳转与持续播放；ASS 的排版、字体与特效不保留。PGS、DVD、DVB 图片字幕在选择后通过兼容转码合成进视频，跟随所选分辨率（自动模式最高 720p），最多同时运行两个兼容播放任务；关闭图片字幕后恢复原播放方式。字幕菜单标注来源、语言和格式。开始播放时自动选择中文，其次英语；语言标记优先，未标明时检查字幕轨标题或外挂文件名的语言后缀（中文、CHS、CHT、zh-CN 等），不根据影片名称判断。中文轨同等条件优先完整文字字幕和简体字幕，只有中文图片字幕时自动进入兼容转码；均无可靠语言标识时保持关闭。手动选择或关闭后，跳转、音轨与播放方式切换不会重新套用自动选择。

## Artplayer 与 React 评估

当前已用 MIT 开源的 **Artplayer 5.4.0** 替换手写主播放控件，包含音量、倍速、全屏、画中画及进度交互。播放器仍占满右侧 Content；音轨、字幕、分辨率、播放方式和倍速以统一图标展示在控制条右侧，与画中画、全屏同行；点击各图标选择具体选项，服务端观看记录继续使用原 API。播放画布覆盖整个右侧 Content，返回使用简洁箭头图标，片名浮在画面上；非全屏时返回与控制条保持可见；全屏播放时约 3 秒无操作后，工具条和左上角导航一同隐藏，鼠标移动或触摸画面可唤回，暂停、菜单展开或键盘焦点操作时保持可见。不再保留独立的标题栏、状态栏和底部表单。

Artplayer 的视频代理将原文件或分片流的相对媒体时钟转换为整部影片时间轴。兼容流跳转仍由 Go/FFmpeg 重新取流，拖动时做短暂合并，避免每个鼠标移动都启动一个转码任务。离开页面时销毁 Artplayer 实例、字幕和事件绑定，回收媒体连接。

依赖资源放在 `ui/public/assets/vendor`，保留上游发行包及 MIT 许可证，并记录版本、来源和 SHA-256。CSS 从上游分发内容中原样提取为外部样式，继续使用现有 CSP；不需要 CDN。更新方法见 [vendor 说明](ui/public/assets/vendor/README.md)。

前端已迁移 React + TypeScript + Vite，保留 Go API 和单二进制部署。目录、生命周期与统一构建方式见 [React 前端说明](docs/frontend-react-assessment.md)。

## TMDB 配置

管理员可从左侧“元数据设置”进入 `/settings/metadata`，选择 API Read Access Token（推荐）或 API Key、填写凭据，并保存首选资料语言（默认简体中文）。申请入口：https://www.themoviedb.org/settings/api 。

“测试连接”使用当前输入；凭据留空时使用已保存值，不会保存草稿。“保存配置”允许离线保存，留空保留旧凭据；切换凭据类型时需重新填写。“移除凭据”仅删除凭据，保留语言选项。保存后浏览器清空凭据输入，不提供读取或显示已保存密钥的接口。离开页面或退出登录会清除未保存的输入。

配置保存在现有 `~/.cache/dinosaur/dinosaur.db` 中，凭据以原值保存，以便服务器访问上游；数据库沿用受限文件权限。配置接口仅管理员可用，写操作和连接测试要求 CSRF。上游连接使用固定 HTTPS 地址、最多 8 秒等待且不跟随重定向；上游错误不会原样返回密钥。测试只验证 TMDB API 凭据及连通性，不验证海报 CDN。

| 方法 | 接口 | 作用 |
| --- | --- | --- |
| GET | `/api/admin/metadata/tmdb` | 返回凭据类型、语言、是否已配置，不返回凭据 |
| PUT | `/api/admin/metadata/tmdb` | 保存 `credential_type`、`language`、`credential`；凭据留空保留 |
| DELETE | `/api/admin/metadata/tmdb` | 删除保存的凭据 |
| POST | `/api/admin/metadata/tmdb/test` | 测试当前输入或已保存凭据，不修改配置 |

## 中文电影资料刮削

Bangumi 接口与使用约定见 [官方 API 文档](https://bangumi.github.io/api/) 和 [User-Agent 约定](https://github.com/bangumi/api/blob/master/docs-raw/user%20agent.md)。请求使用项目身份；TMDB 凭据不会发送给 Bangumi。

扫描完成会自动启动未识别影片的刮削：已配置的 TMDB 优先，缺少凭据、没有明确匹配或来源故障时尝试 Bangumi。Bangumi 使用公开条目接口，无需填写凭据；仅查询动画和影视类型，并区分电影与剧集。管理员也可在电影媒体库页面点击“刮削未识别影片”（遵循当前媒体库筛选），或在“元数据设置”点击“刮削所有未识别影片”。任务在后台串行执行，显示匹配、待确认、失败数量；离开页面不会取消任务，服务停止会中断并记录状态，重启后未识别影片可重试。

- 刮削包括展示片名、原名、简介、上映年份、别名及海报，默认简体中文；缺少简体资料时尝试其他中文翻译，没有中文译名时保留来源名称并提示，不使用机器翻译。
- 自动匹配用文件名解析的片名搜索并核对年份。必须存在唯一年份候选；相差一年还需要规范化片名一致。缺少年份、多个近似候选或无结果会标记待确认，不直接取搜索第一项。
- 已成功识别的影片分别保存 TMDB ID 或 Bangumi ID 与资料，不混用两个来源的 ID。普通扫描、文件修改和批量刮削不再请求已匹配资料；电影文件名、路径与观看记录不变。
- 在电影详情点击“刷新已匹配资料”会按保存的来源和 ID 重新读取资料；“匹配 / 更正电影”可以按片名和年份搜索带来源的候选，或选择 TMDB / Bangumi 并填写对应条目 ID。年份 0 表示不限。手动选择的新匹配也会长期保留。
- 中文片名、原名、文件名解析名与别名均可搜索。普通用户可查看资料，但不能刮削或更正。
- 海报由服务端下载至 `posters/`，通过原有登录保护的图片接口提供；上游只允许固定 TMDB JPEG 图片路径或 Bangumi 官方封面 CDN 的 JPEG 路径，最大 5 MiB，不跟随重定向。海报失败不阻断片名与简介保存。刷新失败保留已匹配的资料。
- 电影和剧集优先使用 TMDB 对应的资料接口，并以 Bangumi 对应类型的条目作为第二选择，剧集操作见 [电视剧说明](docs/television.md)；不自动读取媒体目录中的 NFO，不支持演员资料与合集；Bangumi 自动匹配要求中文名或原名明确一致、年份相符且结果唯一；没有年份或存在歧义时保留人工候选，不猜测原声语言。后台每部影片之间至少间隔 300 毫秒；凭据无效或上游限流会提前结束任务，其他失败记录后继续，不阻塞本地扫描和播放。

| 方法 | 接口 | 作用 |
| --- | --- | --- |
| POST | `/api/admin/metadata/jobs` | 启动后台刮削，支持 `library_id`、`media_id`；单片支持 `refresh` 或指定 `tmdb_id` / `bangumi_id`（二选一） |
| GET | `/api/admin/metadata/jobs` | 最近 10 次任务与进度 |
| GET | `/api/admin/media/{id}/metadata/candidates?q=...&year=...` | 搜索更正候选，省略参数时从文件名取片名和年份 |

同一媒体类型的批量刮削串行执行，重复启动批量任务返回 409。指定 `tmdb_id` 或 `bangumi_id` 的人工确认会返回 202 并进入优先队列，在当前影片处理结束后、下一部自动识别之前执行；后续批量任务不会覆盖人工确认。页面显示排队与匹配状态，并在任务完成后刷新结果。扫描完成事件会合并成一次后续任务，继续处理扫描中新出现的未识别影片。所有写接口要求管理员 Session 与 CSRF。数据库新增资料及任务表，与技术信息分开；技术扫描只更新原有文件信息。完整选型记录见 [中文元数据刮削评估](docs/metadata-scraper-assessment.md)。

## 刮削管理后台

管理员可从左侧“刮削管理”进入 `/settings/scraping`。页面直接显示全部电影和电视剧媒体库、识别状态与名称/别名/文件名筛选，以及媒体识别列表。电影每部一条，剧集按整剧一条，不按分集重复计算；可单独选择电影或电视剧媒体库。列表展示资料来源及 ID、资料语言、更新时间和提示原因，支持详情、匹配更正、重试识别与刷新资料。当前结果每 3 秒自动刷新。批量刮削入口位于“元数据设置”。普通用户无法访问管理接口或侧栏入口。

后台仍保存任务历史和逐片快照，可通过以下 API 查询；重新匹配不改写旧任务结果，源文件移除后仍保留历史记录。

| 方法 | 接口 | 作用 |
| --- | --- | --- |
| GET | `/api/admin/metadata/records` | 当前电影与整剧识别报告，支持 `library_id`、`q`、`status`、`page`、`page_size` |
| GET | `/api/admin/metadata/jobs` | 任务历史，支持 `status`、`page`、`page_size`，默认最近 10 条 |
| GET | `/api/admin/metadata/jobs/{id}` | 任务汇总与逐片快照，支持 `page`、`page_size` |

影片状态支持 `matched`、`unmatched`、`needs_review`、`failed`、`warning`；任务状态支持 `queued`、`running`、`completed`、`failed`、`interrupted`。省略状态表示全部。每页最多 100 条。管理报告只查询本地数据库，不会为查看状态发起上游资料请求。

## 电影详情页

电影详情位于 `/movies/{id}`，作为独立页面占满右侧 Content，保留左侧导航。桌面按海报与影片资料两栏排列，手机使用单栏。片名下方直接提供播放、继续观看和已看标记，简介、匹配资料及媒体信息在同一页面查看。

详情支持刷新、浏览器前进后退及加载失败重试。返回箭头回到进入详情前的电影列表或刮削管理；从详情开始播放后，浏览器返回会恢复详情并读取刚保存的观看进度。资料刷新或已看标记更新不会重复添加详情历史记录。

## NAS 原生部署

提供 Linux/amd64 原生发布包与 systemd 用户服务，无需容器。程序、配套 FFmpeg/ffprobe 使用独立版本目录；运行数据仍统一保存在 `~/.cache/dinosaur/`。默认 NAS 端口为 18096，避免与现有 8096 服务冲突。打包、安装、开机启动、更新和备份方法见 [原生部署说明](docs/native-deployment.md)。

## 电视剧

从侧栏对应的电视剧媒体库进入剧集列表；媒体库类型选择“电视剧”即可自动扫描。支持 `S01E01` / `1x01` 命名、分季浏览、按集观看记录、跨季下一集、TMDB 整剧中文资料及人工更正。命名规则、API 和当前边界见 [电视剧使用说明](docs/television.md)。

## Agent 资料接口

管理员可在“账户安全 → Agent API Key”创建有媒体库、权限和有效期限制的独立 Key。Agent 读取待识别任务及文件上下文，通过 REST API 提交 JSON / NFO 资料、上传海报；无需强制提供 TMDB/Bangumi ID。写入采用版本校验，已确认资料不会被后台刮削覆盖。Key 可随时撤销，不开放视频播放、账户管理或文件删除权限。

完整用法见 [Agent API 文档](internal/server/agent-api.md)，登录后也可从 Key 面板打开；Agent 本身可用 Key 访问 `GET /api/agent/help`。NFO 导入导出通过 HTTP 传输，当前不自动读写媒体目录的 NFO 文件。
