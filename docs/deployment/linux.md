# Linux 服务器部署与网页扫码登录

本地和服务器共用同一套登录界面：网页显示二维码，出现拼图或其他页面内验证时，自动展开后端浏览器的实时画面。用户在画面中手动点击、拖动或使用触屏操作，验证完成后继续扫码。无需服务器桌面、VNC、远程调试端口或浏览器插件。

## 运行环境

- JDK 21、Maven、MySQL 8.0.13+、FFmpeg；前端构建需要 Node.js 18+。
- Linux 默认使用与 `backend/pom.xml` 的 Playwright 版本匹配的 Chromium；Windows 默认使用系统 Edge。
- 浏览器本体和 Linux 系统依赖需要安装。模型推理走已配置的接口，扫码浏览器不要求 GPU。

在项目根目录运行：

```bash
# 安装位置与运行后端时使用的环境变量保持一致。
export PLAYWRIGHT_BROWSERS_PATH="$(pwd)/data/browser"
mvn -f backend/pom.xml exec:java \
  -Dexec.mainClass=com.microsoft.playwright.CLI \
  -Dexec.args="install --with-deps chromium"
```

系统依赖安装需要相应管理员权限。浏览器文件应由运行后端的用户拥有，或具有该用户所需的读取与执行权限。升级 Playwright 后重新运行安装命令，不能混用不同版本的浏览器缓存。[Playwright 官方安装说明](https://playwright.dev/java/docs/browsers)

## 配置、构建与启动

按根目录 README 初始化数据库，填写 `backend/application-local.yml`，或设置以下环境变量：

```bash
export SPRING_DATASOURCE_URL='jdbc:mysql://127.0.0.1:3306/zhishiku?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowMultiQueries=true'
export SPRING_DATASOURCE_USERNAME='zhishiku'
# 由部署平台注入 SPRING_DATASOURCE_PASSWORD，不把实际密码写入脚本或仓库。
export APP_DOUYIN_BROWSER_CHANNEL='auto'
export APP_DOUYIN_HEADLESS='true'
export SERVER_PORT='8081'
```

```bash
mvn -f backend/pom.xml clean package
npm --prefix frontend ci
npm --prefix frontend run build
cd backend
java -jar target/zhishiku-1.0.0.jar
```

`PLAYWRIGHT_BROWSERS_PATH` 必须传给实际运行 JAR 的用户、systemd 服务或容器。若 FFmpeg 不在 PATH，设置 `APP_FFMPEG_DIR`。数据目录默认是相对后端工作目录的 `../data`，也可通过 `APP_DATA_DIR` 指定；持久保存整个数据目录和 MySQL 数据。

可在本机配置中调整登录资源上限：

```yaml
app:
  douyin:
    browser-channel: auto
    headless: true
    max-login-sessions: 3
    login-timeout-seconds: 300
```

同一网页会话重复请求会复用正在进行的登录任务。全局上限包含正在启动及关闭中的浏览器；每个登录任务到期、关闭或完成后释放浏览器和内存中的画面。

## 同域反向代理

前端静态资源与 `/api/` 使用同一个站点，保留 Cookie。登录任务绑定创建它的网页会话，其他会话即使拿到任务编号也不能读取画面或发送操作。会话 Cookie 使用独立名称 `ZHISHIKU_SESSION`，避免本机同时运行其他项目时被通用的 `JSESSIONID` 覆盖。

Nginx 示例（已有 HTTPS 站点的 `server` 块内）：

```nginx
root /var/www/zhishiku;
index index.html;

location / {
    try_files $uri $uri/ /index.html;
}

location /api/ {
    proxy_pass http://127.0.0.1:8081;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_read_timeout 600s;
    proxy_cache off;
}

location /media/ {
    proxy_pass http://127.0.0.1:8081;
    proxy_set_header Host $host;
}
```

将 `frontend/dist/` 中的文件部署到静态资源目录。画面与操作都经过普通 HTTP API，不需要 WebSocket 升级，也不额外开放浏览器端口。登录接口返回 `Cache-Control: no-store, private`，不要在网关对这些接口启用共享缓存。

当前浏览器任务与 HTTP 会话保存在单个后端进程内。多实例部署需要将同一会话的请求固定到同一实例；后端重启后，进行中的扫码需重新发起，已保存的账号不受影响。本项目现有工作台没有独立的用户鉴权系统，外网部署应置于已有的登录网关或访问保护之后；登录画面的会话隔离不替代工作台访问控制。

## 登录和迁移

1. 打开“系统设置 → 抖音账号 → 扫码添加账号”。
2. 如果出现验证，直接在网页展开的画面中手动完成；鼠标和触屏均可操作。也可主动“展开登录页面”，选择扫码入口。
3. 使用手机抖音扫描二维码，并在手机上确认。
4. 成功后，登录态保存在运行后端的机器上。二维码和实时画面不写入磁盘，结束后清除内存缓存。

账号迁移需要同时迁移 `douyin_account` 数据库记录和 `data/accounts/` 下对应文件；这些文件不应提交到 GitHub。迁移后需在目标机器检测并实际拉取验证；平台要求重新验证时，重新扫码。已有账号的登录态格式未变，Windows 与 Linux 使用相同的加载逻辑。

验证码是否通过仍由抖音决定。本功能只转发用户的真实操作，不识别验证码、不计算滑块位置、不自动生成拖动轨迹。短信、手机确认及其他本人验证仍由用户完成。

## 验证

```bash
mvn -f backend/pom.xml test
npm --prefix frontend test

# 可选：真实无界面浏览器验证，使用本地普通拖动控件，不访问抖音。
mvn -f backend/pom.xml -Dtest=RemoteLoginBrowserTest \
  -Dzhishiku.browser-test=true test
```

真实扫码确认需要账号持有人在手机完成。部署验收还应覆盖：网页出现二维码、出现验证时在同一登录会话继续、关闭后释放浏览器、后端重启后能复用已保存账号。
