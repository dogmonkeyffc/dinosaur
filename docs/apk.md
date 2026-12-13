# Android 应用升级

管理员在 Web「系统设置 → 应用更新」选择「上传 APK」。服务端从签名包读取手机或电视包名、版本名和版本号，校验当前预览版证书及 APK v2 或更高版本签名。仅接受 128 MiB 以内的完整安装包。同一文件可重复提交，拒绝覆盖同一版本号的不同文件或降级。更新文件存放在服务端数据目录下的 `apks/`，每端保留最新包。NAS 共享目录里的手动安装包独立保存。

## 自动发布

在同一页面生成上传 PAT，复制到发布环境的密钥存储。每位管理员有一个有效期 90 天的上传 PAT，仅能上传 APK。重新生成会替换旧令牌，也可以直接撤销。服务端仅保存令牌摘要，账号被停用或失去管理权限后不能使用。

```sh
curl --fail-with-body --show-error \
  -H "Authorization: Bearer $DINOSAUR_APK_PAT" \
  -H 'Content-Type: application/vnd.android.package-archive' \
  --data-binary "@$APK_PATH" \
  https://dinosaur.monkeydog.com/api/admin/apks
```

请求正文直接发送 APK 文件。成功返回 HTTP 201 和 client、package、version、code、sha256。400 表示安装包或签名无效，401 表示令牌无效，409 表示版本冲突，413 表示文件过大。反向代理需为此路径单独放宽上传限制。

## 客户端更新

首次手动安装支持升级的手机版 1.0.11 或电视版 1.0.4。已登录的客户端启动时检查更新，也可从手机设置或电视侧栏选择「检查更新」。客户端使用登录凭据访问 `GET /api/apks/{client}` 和 `GET /api/apks/{client}/download`，其中 client 为 mobile 或 tv。下载后校验 SHA-256、包名、版本和签名，按系统提示授权并确认安装。
