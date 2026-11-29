package com.mc.chatbridge;
import java.io.File;

public final class AdminPage {

    private AdminPage() {
    }

    private static final String CSS = """
            *{box-sizing:border-box}
            body{margin:0;background:#0b0f14;color:#e6edf3;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI','PingFang SC','Microsoft YaHei',sans-serif;}
            .wrap{max-width:1040px;margin:0 auto;padding:20px 16px 60px;}
            header{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:14px;flex-wrap:wrap;}
            .logo{font-size:20px;font-weight:700;letter-spacing:.3px}
            .logo span{color:#2ecc8f}
            .state{display:flex;align-items:center;gap:8px;font-size:13px;color:#93a2b1}
            .dot{width:9px;height:9px;border-radius:50%;background:#f05252;box-shadow:0 0 8px #f05252}
            .dot.ok{background:#2ecc8f;box-shadow:0 0 8px #2ecc8f}
            nav{display:flex;gap:6px;overflow-x:auto;padding-bottom:8px;margin-bottom:12px;scrollbar-width:none}
            nav::-webkit-scrollbar{display:none}
            .tabbtn{border:1px solid #243040;background:#111823;color:#93a2b1;border-radius:999px;padding:7px 13px;font-size:12px;white-space:nowrap;cursor:pointer}
            .tabbtn.active{background:#173a2e;border-color:#2ecc8f;color:#9ff0c8}
            .card{background:#151b23;border:1px solid #243040;border-radius:16px;padding:16px;margin-bottom:14px;}
            .tab{display:none}.tab.active{display:block}
            h2{font-size:15px;margin:0 0 12px;font-weight:600;color:#e6edf3}
            h3{font-size:13px;margin:16px 0 8px;color:#93a2b1;font-weight:500}
            .grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:10px}
            .stat{background:#111823;border:1px solid #1e2836;border-radius:12px;padding:12px}
            .stat .k{font-size:11px;color:#93a2b1;margin-bottom:6px}
            .stat .v{font-size:15px;font-weight:600;word-break:break-all}
            .mono{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace}
            label{display:block;font-size:12px;color:#93a2b1;margin:10px 0 6px}
            input[type=text],input[type=number],input[type=password],input[type=search],select,textarea{width:100%;background:#0f1620;border:1px solid #26313f;border-radius:10px;color:#e6edf3;padding:10px 12px;font-size:14px;outline:none}
            textarea{min-height:78px;resize:vertical;line-height:1.6}
            .picker{position:relative;width:100%;touch-action:none;user-select:none;border-radius:12px;overflow:hidden;border:1px solid #243040;background:#0f1620;min-height:100px}
            .picker img{display:block;width:100%;height:auto;pointer-events:none}
            .picker .sel{position:absolute;border:2px solid #ff4d4d;background:rgba(255,77,77,.12);box-shadow:0 0 0 9999px rgba(0,0,0,.28);pointer-events:none}
            .picker .tip{position:absolute;left:8px;top:8px;background:rgba(0,0,0,.7);color:#ffe6a3;font-size:11px;padding:3px 7px;border-radius:6px;pointer-events:none}
            input:focus,select:focus{border-color:#2ecc8f}
            .row{display:flex;gap:10px;flex-wrap:wrap}
            .row>div{flex:1;min-width:120px}
            .check{display:flex;align-items:center;gap:8px;font-size:13px;color:#c8d3de;margin:10px 0}
            .check input{width:16px;height:16px;accent-color:#2ecc8f}
            .btn{display:inline-block;border:none;border-radius:10px;padding:9px 14px;font-size:13px;font-weight:600;cursor:pointer;background:#2ecc8f;color:#062015;text-decoration:none}
            .btn.ghost{background:#1b2532;color:#e6edf3;border:1px solid #2b3847}
            .btn.danger{background:#2a1416;color:#f05252;border:1px solid #5c2a2e}
            .btn.small{padding:6px 10px;font-size:12px}
            .table-wrap{width:100%;overflow-x:auto;-webkit-overflow-scrolling:touch}
            table{width:100%;border-collapse:collapse;font-size:12px}
            th,td{text-align:left;padding:7px 8px;border-bottom:1px solid #1d2733;vertical-align:top}
            th{color:#93a2b1;font-weight:500;font-size:11px}
            td.mono{font-family:ui-monospace,Menlo,Consolas,monospace;white-space:nowrap}
            .muted{color:#93a2b1;font-size:12px;line-height:1.7}
            .notice{background:#12291f;border:1px solid #1f5c40;color:#9ff0c8;padding:10px 14px;border-radius:10px;font-size:13px;margin-bottom:14px;word-break:break-all}
            .warn{background:#2a2412;border:1px solid #5c4a1f;color:#ffe6a3;padding:10px 14px;border-radius:10px;font-size:12px;margin:10px 0;line-height:1.6}
            .code{background:#0d1117;border:1px solid #21262d;border-radius:10px;padding:12px;font-family:ui-monospace,Menlo,Consolas,monospace;font-size:12px;color:#9ff0c8;white-space:pre-wrap;word-break:break-all}
            .shot{width:100%;border-radius:12px;border:1px solid #243040;background:#0f1620;min-height:110px}
            .badge{display:inline-block;padding:3px 8px;border-radius:999px;font-size:11px;border:1px solid}
            .badge.ok{color:#9ff0c8;background:#12291f;border-color:#1f5c40}
            .badge.bad{color:#ffb4b4;background:#2a1416;border-color:#5c2a2e}
            .badge.warnb{color:#ffe6a3;background:#2a2412;border-color:#5c4a1f}
            .pathbar{display:flex;gap:8px;align-items:center;margin:8px 0;flex-wrap:wrap}
            .path{font-family:ui-monospace,Menlo,Consolas,monospace;font-size:12px;color:#9ff0c8;word-break:break-all}
            .actions{white-space:nowrap}
            .actions a,.actions button{margin-right:6px}
            @media(max-width:600px){.wrap{padding:14px 12px 50px}header{gap:8px}.grid{grid-template-columns:repeat(2,1fr)}}
            """;

    public static String login(String error) {
        String err = error == null || error.isEmpty() ? ""
                : "<div class=\"notice\" style=\"background:#2a1416;border-color:#5c2a2e;color:#ffb4b4\">" + Util.htmlEscape(error) + "</div>";
        String tpl = """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>MC 聊天桥 · 登录</title><style>{{CSS}}
                body{display:flex;align-items:center;justify-content:center;min-height:100vh}
                .login{width:100%;max-width:360px;background:#151b23;border:1px solid #243040;border-radius:18px;padding:24px}
                .login h1{font-size:18px;margin:0 0 4px}.login p{color:#93a2b1;font-size:12px;margin:0 0 18px}
                </style></head><body><div class="login">
                <h1>MC 聊天桥 · 后台</h1><p>输入后台密码以管理接口、文件与日志</p>{{ERR}}
                <form method="post" action="admin.php">
                <input type="hidden" name="action" value="login">
                <label>后台密码</label>
                <input type="password" name="password" autocomplete="current-password" autofocus>
                <div style="height:16px"></div>
                <button class="btn" type="submit" style="width:100%">登录</button>
                </form>
                <p style="margin-top:16px;color:#6f7f8f">初始密码不在网页与文档中展示，请查看手机 App 首页「初始密码」。</p>
                </div></body></html>
                """;
        return tpl.replace("{{CSS}}", CSS).replace("{{ERR}}", err);
    }

    public static String dashboard(Config cfg, android.content.Context context, String csrf, String notice) {
        boolean running = CaptureService.isRunning();
        long started = CaptureService.startedAt();
        long uptime = started > 0 ? System.currentTimeMillis() - started : 0;
        String ip = Util.localIp();
        int port = cfg.port();
        String ipText = ip.isEmpty() ? "手机IP" : ip;
        String adminUrl = "http://" + ipText + ":" + port + "/admin.php";
        String apiUrl = "http://" + ipText + ":" + port + "/api.php";

        String noticeHtml = notice == null || notice.isEmpty() ? "" : "<div class=\"notice\">" + Util.htmlEscape(notice) + "</div>";
        String quick = postButton("clearMessages", csrf, "清空已存消息", "ghost")
                + postButton("regenKey", csrf, "重新生成 API 密钥", "ghost")
                + postButton("clearLogs", csrf, "清空日志", "ghost")
                + postButton("restartHttp", csrf, "重启 HTTP 服务", "ghost")
                + postButton("stopCapture", csrf, "停止聊天监听", "danger");

        String fields = checkBox("f_text", "text 正文", cfg.fieldText())
                + checkBox("f_sender", "sender 发送者", cfg.fieldSender())
                + checkBox("f_time", "time 时间", cfg.fieldTime())
                + checkBox("f_id", "id 序号", cfg.fieldId())
                + checkBox("f_raw", "raw 原始整行", cfg.fieldRaw())
                + checkBox("f_self", "self 是否本机玩家", cfg.fieldSelf())
                + checkBox("f_keywords", "keywords 命中关键词", cfg.fieldKeywords())
                + checkBox("f_blocked", "blocked 是否被屏蔽", cfg.fieldBlocked());

        String regionDisplay = cfg.regionPreset() == 2 ? "block" : "none";
        float[] rr = cfg.regionRatios();

        String examples = "GET  " + apiUrl + "?limit=10\n"
                + "GET  " + apiUrl + "?format=text\n"
                + "GET  " + apiUrl + "?since_id=123&fields=id,time,sender,text\n"
                + "GET  " + apiUrl + "?q=你好&type=chat&order=desc&pretty=1\n"
                + "GET  " + apiUrl + "?self=1&keyword=关键词\n"
                + "GET  " + apiUrl + "?format=csv\n"
                + "GET  " + apiUrl + "?blocked=1&fields=id,time,sender,text,keywords,blocked\n"
                + "带密钥：" + apiUrl + "?key=" + cfg.apiKey() + "\n"
                + "curl  \"" + apiUrl + "?limit=5" + (cfg.requireKey() ? "&key=" + cfg.apiKey() : "") + "\"";

        String roots = rootOptions(context);
        String permButtons = ""
                + postButton("openSetting", csrf, "通知权限设置", "ghost", "which", "app")
                + postButton("openSetting", csrf, "所有文件访问", "ghost", "which", "allfiles")
                + postButton("openSetting", csrf, "悬浮窗权限", "ghost", "which", "overlay")
                + postButton("openSetting", csrf, "忽略电池优化", "ghost", "which", "battery")
                + postButton("openSetting", csrf, "无障碍设置", "ghost", "which", "accessibility");

        String shizukuState = ShizukuHelper.stateText(context);
        String shizukuBtns = postButton("shizukuRequest", csrf, "申请 Shizuku 授权", "ghost")
                + postButton("shizukuEnhance", csrf, "执行增强（文件权限 + 省电白名单）", "ghost");
        String chatClear = postButton("clearMessages", csrf, "清空全部记录", "danger");

        String tpl = """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>MC 聊天桥 · 后台</title><style>{{CSS}}</style></head><body><div class="wrap">
                <header><div class="logo">MC <span>聊天桥</span></div>
                <div class="state"><span class="dot {{DOT}}" id="dot"></span><span id="stateText">{{STATE}}</span>
                <form method="post" action="admin.php" style="margin-left:6px">
                <input type="hidden" name="action" value="logout"><input type="hidden" name="csrf" value="{{CSRF}}">
                <button class="btn ghost small" type="submit">退出</button></form></div></header>
                {{NOTICE}}
                <nav>
                <button class="tabbtn active" data-tab="overview">概览</button>
                <button class="tabbtn" data-tab="api">接口与保活</button>
                <button class="tabbtn" data-tab="files">文件管理</button>
                <button class="tabbtn" data-tab="keep">权限中心</button>
                <button class="tabbtn" data-tab="chats">聊天记录</button>
                <button class="tabbtn" data-tab="logs">日志</button>
                <button class="tabbtn" data-tab="account">账号</button>
                </nav>

                <section class="tab active" id="tab-overview">
                <div class="card"><h2>运行状态</h2><div class="grid">
                <div class="stat"><div class="k">监听状态</div><div class="v" id="stRun">{{RUN}}</div></div>
                <div class="stat"><div class="k">HTTP 端口</div><div class="v" id="stPort">{{PORT}}</div></div>
                <div class="stat"><div class="k">手机 IP</div><div class="v" id="stIp">{{IP}}</div></div>
                <div class="stat"><div class="k">已存消息</div><div class="v" id="stMsg">{{MSG}}</div></div>
                <div class="stat"><div class="k">运行时长</div><div class="v" id="stUptime">{{UPTIME}}</div></div>
                <div class="stat"><div class="k">电池 / 屏幕</div><div class="v" id="stBattery">—</div></div>
                <div class="stat"><div class="k">存储剩余</div><div class="v" id="stStorage">—</div></div>
                <div class="stat"><div class="k">悬浮窗</div><div class="v" id="stOverlay">—</div></div>
                <div class="stat"><div class="k">守护服务</div><div class="v" id="stGuard">—</div></div>
                </div>
                <div class="muted" style="margin-top:12px">后台地址：<span class="mono">{{ADMIN_URL}}</span><br>
                接口地址：<span class="mono">{{API_URL}}</span></div></div>

                <div class="card"><h2>快捷操作</h2><div class="row" style="gap:8px">{{QUICK}}</div></div>

                <div class="card"><h2>截屏预览</h2>
                <p class="muted">红框为当前识别区域。可用来确认聊天栏是否完整落在框内。</p>
                <img class="shot" id="shot" alt="截屏预览" src="admin.php?action=shot&t={{T}}" onerror="this.style.display='none';document.getElementById('shotTip').style.display='block'">
                <p class="muted" id="shotTip" style="display:none">暂无画面：请回到 App 启动监听，并让游戏保持前台。</p>
                <button class="btn ghost small" type="button" onclick="refreshShot()">刷新截屏</button></div>
                </section>

                <section class="tab" id="tab-api">
                <form method="post" action="admin.php"><input type="hidden" name="action" value="save">
                <input type="hidden" name="csrf" value="{{CSRF}}">
                <div class="card"><h2>接口与识别</h2>
                <div class="row"><div><label>HTTP 端口</label><input type="number" name="port" min="1024" max="65535" value="{{PORT}}"></div>
                <div><label>单次返回条数上限</label><input type="number" name="maxMessages" min="1" max="1000" value="{{MAXMSG}}"></div>
                <div><label>识别间隔（毫秒）</label><input type="number" name="interval" min="300" max="20000" value="{{INTERVAL}}"></div></div>
                <div class="check"><input type="checkbox" id="requireKey" name="requireKey" value="1"{{REQKEY}}><label for="requireKey" style="margin:0">调用 api.php 必须携带密钥</label></div>
                <label>API 密钥</label><input type="text" name="apiKey" class="mono" value="{{APIKEY}}">
                <p class="muted">携带方式：<span class="mono">?key=密钥</span>、请求头 <span class="mono">X-API-Key</span> 或 <span class="mono">Authorization: Bearer 密钥</span>。</p>
                <h3>本机玩家与关键词</h3>
                <div class="row"><div><label>本机游戏名（自己的玩家名）</label><input type="text" name="selfName" value="{{SELF_NAME}}" placeholder="1257奥利给"></div></div>
                <div class="row"><div><label>检测关键词（换行或逗号分隔）</label><textarea name="includeKeywords" placeholder="例如：钻石、交易、管理员">{{INCLUDE_KEYWORDS}}</textarea></div>
                <div><label>屏蔽关键词（命中的消息不会出现在默认 API）</label><textarea name="blockKeywords" placeholder="例如：广告、刷屏">{{BLOCK_KEYWORDS}}</textarea></div></div>
                <p class="muted">本机游戏名用于标记 <span class="mono">self</span>，并自动加入检测词；检测关键词会写进每条消息的 <span class="mono">keywords</span>，可用 <span class="mono">?keyword=</span> 或 <span class="mono">?self=1</span> 过滤。屏蔽关键词仍在后台记录中可查，但不进入默认 API。</p>
                <h3>输出字段</h3><div class="row">{{FIELDS}}</div>
                <h3>识别区域</h3><select name="regionPreset" onchange="document.getElementById('customRegion').style.display=(this.value==='2'?'block':'none')">{{REGION_OPTIONS}}</select>
                <div id="customRegion" style="display:{{REGION_DISPLAY}}"><div class="row" style="margin-top:10px">
                <div><label>左 x0（0-1）</label><input type="number" step="0.01" min="0" max="1" name="rx0" value="{{RX0}}"></div>
                <div><label>上 y0（0-1）</label><input type="number" step="0.01" min="0" max="1" name="ry0" value="{{RY0}}"></div>
                <div><label>右 x1（0-1）</label><input type="number" step="0.01" min="0" max="1" name="rx1" value="{{RX1}}"></div>
                <div><label>下 y1（0-1）</label><input type="number" step="0.01" min="0" max="1" name="ry1" value="{{RY1}}"></div>
                </div></div>
                <div class="picker" id="regionPicker">
                <img id="pickerImg" alt="框选预览" src="admin.php?action=shot&t={{T}}" onload="pickerReady()" onerror="pickerFail()">
                <div class="sel" id="pickerBox" style="display:none"></div>
                <div class="tip">在截图上按住拖动，框住中间的聊天内容区</div>
                </div>
                <div class="row" style="gap:8px;margin-top:8px">
                <button class="btn ghost small" type="button" onclick="refreshPicker()">刷新截图</button>
                <button class="btn ghost small" type="button" onclick="applyPicker()">应用框选</button>
                <button class="btn ghost small" type="button" onclick="resetPicker()">恢复默认</button>
                <span class="muted" id="pickerHint">拖动后点“应用框选”，再保存设置。</span></div>
                <div class="check"><input type="checkbox" id="ocrEnhance" name="ocrEnhance" value="1"{{OCRENHANCE}}><label for="ocrEnhance" style="margin:0">OCR 增强（放大 + 彩色字/阴影对比增强，推荐开启）</label></div>
                <div class="check"><input type="checkbox" id="saveHistory" name="saveHistory" value="1"{{SAVEHISTORY}}><label for="saveHistory" style="margin:0">自动保存聊天记录（最多 1000 条，App 重启不丢失）</label></div>
                <div class="check"><input type="checkbox" id="includeSystem" name="includeSystem" value="1"{{SYSTEM}}><label for="includeSystem" style="margin:0">保留系统消息（加入/离开等）</label></div>
                <div class="check"><input type="checkbox" id="logsEnabled" name="logsEnabled" value="1"{{LOGS}}><label for="logsEnabled" style="margin:0">记录访问日志</label></div>

                <h3>省电与保活</h3>
                <div class="check"><input type="checkbox" id="keepScreenOn" name="keepScreenOn" value="1"{{KEEPSCREEN}}><label for="keepScreenOn" style="margin:0">强制屏幕常亮（不自动熄屏）</label></div>
                <div class="check"><input type="checkbox" id="overlayEnabled" name="overlayEnabled" value="1"{{OVERLAY}}><label for="overlayEnabled" style="margin:0">显示悬浮控制按钮（其他应用/游戏上可启停）</label></div>
                <div class="check"><input type="checkbox" id="autoStartHttp" name="autoStartHttp" value="1"{{AUTOSTART}}><label for="autoStartHttp" style="margin:0">开机/被系统重启后自动恢复 HTTP 与悬浮窗</label></div>
                <div class="check"><input type="checkbox" id="keepAlive" name="keepAlive" value="1"{{KEEPALIVE}}><label for="keepAlive" style="margin:0">后台保活（15 分钟心跳 + 前台服务）</label></div>
                <div style="height:8px"></div><button class="btn" type="submit">保存全部设置</button>
                <p class="muted">修改端口后 HTTP 会自动重启；悬浮窗开关需要「显示在其他应用上层」权限。</p>
                </div></form>

                <div class="card"><h2>API 示例</h2><div class="code">{{EXAMPLES}}</div>
                <div class="muted" style="margin-top:8px">参数：limit、since_id、since_time、q、sender、type、order、fields、format(json/jsonl/csv/text)、wrap=0、meta=0、pretty=1、system=1、key。</div></div>
                </section>

                <section class="tab" id="tab-files">
                <div class="card"><h2>文件管理</h2>
                <div id="filePermWarn" class="warn" style="display:none">未开启「所有文件访问」权限，内部存储目录可能只能看到很少内容。请到「权限中心」开启。</div>
                <div class="row"><div style="flex:0 0 150px"><label>根目录</label><select id="fileRoot" onchange="loadFiles(this.value,'')">{{ROOTS}}</select></div>
                <div style="flex:1"><label>当前路径</label><input type="text" id="filePathInput" class="mono" onchange="loadFiles(curRoot,this.value)"></div></div>
                <div class="pathbar"><button class="btn ghost small" type="button" onclick="fileUp()">↑ 上级</button>
                <span class="path" id="filePath">/</span>
                <label class="check" style="margin:0"><input type="checkbox" id="fileAuto" checked> 自动刷新（监控）</label>
                <button class="btn ghost small" type="button" onclick="loadFiles(curRoot,curPath)">刷新</button></div>
                <form method="post" action="admin.php" class="row" style="margin:10px 0">
                <input type="hidden" name="action" value="mkdir"><input type="hidden" name="csrf" value="{{CSRF}}">
                <input type="hidden" name="root" id="mkdirRoot"><input type="hidden" name="path" id="mkdirPath">
                <div style="flex:1"><input type="text" name="name" placeholder="新建文件夹名称"></div>
                <div style="flex:0 0 110px"><button class="btn ghost" type="submit" style="width:100%">新建</button></div>
                </form>
                <div class="table-wrap"><table><thead><tr><th>名称</th><th>类型</th><th>大小</th><th>修改时间</th><th>操作</th></tr></thead>
                <tbody id="fileBody"><tr><td colspan="5" class="muted">加载中…</td></tr></tbody></table></div>
                <p class="muted">下载链接需要保持后台登录；删除会直接删掉文件/文件夹，请谨慎操作。</p></div>
                </section>

                <section class="tab" id="tab-keep">
                <div class="card"><h2>权限中心</h2><div class="grid">
                <div class="stat"><div class="k">通知权限</div><div class="v"><span class="badge bad" id="bNotif">检测中</span></div></div>
                <div class="stat"><div class="k">所有文件访问</div><div class="v"><span class="badge bad" id="bAllFiles">检测中</span></div></div>
                <div class="stat"><div class="k">悬浮窗权限</div><div class="v"><span class="badge bad" id="bOverlayPerm">检测中</span></div></div>
                <div class="stat"><div class="k">忽略电池优化</div><div class="v"><span class="badge bad" id="bBattery">检测中</span></div></div>
                <div class="stat"><div class="k">无障碍服务</div><div class="v"><span class="badge warnb" id="bAccess">检测中</span></div></div>
                <div class="stat"><div class="k">悬浮窗运行</div><div class="v"><span class="badge bad" id="bOverlay">检测中</span></div></div>
                </div>
                <p class="muted">这些权限必须在手机系统里手动确认。点下面的按钮会让手机弹出对应设置页（若系统限制后台启动界面，请回到 App 内操作）。</p>
                <div class="row" style="gap:8px">{{PERM_BUTTONS}}</div></div>

                <div class="card"><h2>Shizuku 增强</h2>
                <p class="muted">Shizuku 利用 ADB 授权，可在无 Root 下补足「所有文件访问」和更彻底的省电白名单。当前状态：<span class="badge warnb" id="bShizuku">{{SHIZUKU_STATE}}</span></p>
                <div class="row" style="gap:8px">{{SHIZUKU_BUTTONS}}</div>
                <p class="muted" style="margin-top:10px">需要先安装 Shizuku 并按它提示用 ADB/无线调试启动服务。</p></div>

                <div class="card"><h2>保活说明</h2>
                <p class="muted">Android 没有 Root 时无法做到绝对不被杀。本 App 已尽量使用：投屏前台服务 + 守护前台服务 + JobScheduler 周期任务 + 15 分钟 Alarm 心跳 + 屏幕常亮 + 忽略电池优化 + 开机自恢复 + 可选悬浮窗 + Shizuku 白名单。部分品牌还需要在系统设置里允许「自启动 / 后台运行 / 锁定后台」。</p></div>
                </section>

                <section class="tab" id="tab-chats">
                <div class="card"><h2>聊天记录</h2>
                <div class="row"><div style="flex:1"><input type="search" id="chatQ" placeholder="搜索内容或发送者" onchange="loadChats()"></div>
                <div style="flex:0 0 100px"><button class="btn ghost" type="button" style="width:100%" onclick="loadChats()">搜索</button></div></div>
                <div class="row" style="gap:8px;margin-top:10px">
                <a class="btn ghost small" href="export?format=csv">导出 CSV</a>
                <a class="btn ghost small" href="export?format=json">导出 JSON</a>
                <a class="btn ghost small" href="export?format=txt">导出 TXT</a>
                <a class="btn ghost small" href="export?format=backup">备份 JSON</a>
                {{CHAT_CLEAR}}
                </div>
                <details style="margin-top:10px"><summary class="muted" style="cursor:pointer">导入聊天记录备份（会覆盖现有记录）</summary>
                <form method="post" action="admin.php" style="margin-top:8px"><input type="hidden" name="action" value="importChats">
                <input type="hidden" name="csrf" value="{{CSRF}}">
                <textarea name="json" class="mono" placeholder="把备份 JSON 粘贴到这里，支持 {"messages":[...]} 或 [...]"></textarea>
                <div style="height:8px"></div><button class="btn ghost" type="submit" onclick="return confirm('导入会覆盖当前全部聊天记录，确定继续？')">导入并覆盖</button></form></details>
                <div class="table-wrap" style="margin-top:10px"><table><thead><tr><th>时间</th><th>类型</th><th>来源</th><th>发送者</th><th>内容</th><th>操作</th></tr></thead>
                <tbody id="chatBody"><tr><td colspan="6" class="muted">加载中…</td></tr></tbody></table></div></div>
                </section>

                <section class="tab" id="tab-logs">
                <div class="card"><h2>访问日志</h2>
                <div class="table-wrap"><table><thead><tr><th>时间</th><th>来源 IP</th><th>请求</th><th>状态</th><th>备注</th></tr></thead>
                <tbody id="logBody"><tr><td colspan="5" class="muted">加载中…</td></tr></tbody></table></div></div>
                </section>

                <section class="tab" id="tab-account">
                <div class="card"><h2>修改后台密码</h2>
                <form method="post" action="admin.php"><input type="hidden" name="action" value="setPassword">
                <input type="hidden" name="csrf" value="{{CSRF}}">
                <label>新密码（6-64 位）</label><input type="password" name="newPassword" maxlength="64">
                <div style="height:12px"></div><button class="btn ghost" type="submit">更新密码</button></form>
                <p class="muted">初始密码只在手机 App 首页显示，本页面与说明文档不再明文展示。忘记密码可在系统设置里清除 App 数据恢复初始密码。</p></div>
                <div class="card"><h2>关于</h2><p class="muted">MC 聊天桥 v1.2.0 · 无需 Root · Android 10–16<br>默认端口 6486 · 中间区 OCR · 记录备份 · 文件管理 · 悬浮窗 · 多路径保活 · Shizuku</p></div>
                </section>

                <p class="muted" style="text-align:center">MC 聊天桥 v1.2.0</p>
                </div>
                <script>
                const CSRF='{{CSRF}}';
                let curRoot='{{INIT_ROOT}}';let curPath='';let curParent='';
                function $(id){return document.getElementById(id);}
                function esc(s){return String(s==null?'':s).replace(/[&<>"']/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c];});}
                async function j(u){try{const r=await fetch(u,{cache:'no-store'});return await r.json();}catch(e){return null;}}
                function badge(id,ok,textOk,textBad){const el=$(id);if(!el)return;el.className='badge '+(ok?'ok':'bad');el.textContent=ok?textOk:textBad;}
                function human(ms){if(!ms||ms<0)return '—';const s=Math.floor(ms/1000);const h=Math.floor(s/3600);const m=Math.floor((s%3600)/60);const ss=s%60;return (h?h+'时':'')+(m?m+'分':'')+ss+'秒';}
                function showTab(name){
                  document.querySelectorAll('.tab').forEach(function(t){t.classList.toggle('active',t.id==='tab-'+name);});
                  document.querySelectorAll('.tabbtn').forEach(function(b){b.classList.toggle('active',b.getAttribute('data-tab')===name);});
                  if(name==='files'){loadFiles(curRoot,curPath);}
                  if(name==='chats'){loadChats();}
                  if(name==='logs'){refreshLogs();}
                }
                document.querySelectorAll('.tabbtn').forEach(function(b){b.addEventListener('click',function(){showTab(b.getAttribute('data-tab'));});});

                function jsq(s){return String(s==null?'':s).replace(/\\\\/g,'\\\\\\\\').replace(/'/g,"\\\\'").replace(/\\r/g,'\\\\r').replace(/\\n/g,'\\\\n');}
                function attr(s){return esc(jsq(s));}
                function rootLabel(roots,k){for(const r of roots){if(r.key===k)return r.label;}return k;}
                async function loadFiles(root,path){
                  curRoot=root||'internal';curPath=path||'';
                  const d=await j('admin.php?ajax=files&root='+encodeURIComponent(curRoot)+'&path='+encodeURIComponent(curPath)+'&t='+Date.now());
                  if(!d||!d.ok)return;
                  curPath=d.path||'';curParent=d.parent||'';
                  $('fileRoot').value=curRoot;
                  $('filePathInput').value=curPath;
                  $('filePath').textContent=(rootLabel(d.roots,curRoot)+'/'+curPath).replace(/\\/$/,'');
                  $('mkdirRoot').value=curRoot;$('mkdirPath').value=curPath;
                  $('filePermWarn').style.display=d.all_files?'none':'block';
                  const b=$('fileBody');
                  if(d.error){b.innerHTML='<tr><td colspan=5 class="muted">'+esc(d.error)+'</td></tr>';return;}
                  if(!d.entries.length){b.innerHTML='<tr><td colspan=5 class="muted">空目录</td></tr>';return;}
                  b.innerHTML=d.entries.map(function(e){
                    const nm=e.dir?`<a href="javascript:void(0)" onclick="loadFiles(curRoot,'${attr(e.rel)}')">${esc(e.name)}</a>`:esc(e.name);
                    const act=e.dir?`<a class="btn ghost small" href="javascript:void(0)" onclick="loadFiles(curRoot,'${attr(e.rel)}')">打开</a>`
                      :`<a class="btn ghost small" href="download?root=${encodeURIComponent(curRoot)}&path=${encodeURIComponent(e.rel)}">下载</a>`;
                    const del=`<form method="post" action="admin.php" style="display:inline" onsubmit="return confirm('确定删除 ${attr(e.rel)} 吗？不可恢复')">`
                      +`<input type="hidden" name="action" value="deleteFile"><input type="hidden" name="csrf" value="${CSRF}">`
                      +`<input type="hidden" name="root" value="${curRoot}"><input type="hidden" name="dir" value="${esc(curPath)}"><input type="hidden" name="path" value="${esc(e.rel)}"><input type="hidden" name="confirm" value="1">`
                      +`<button class="btn danger small" type="submit">删除</button></form>`;
                    return '<tr><td>'+nm+'</td><td>'+(e.dir?'文件夹':'文件')+'</td><td class="mono">'+(e.dir?'—':esc(e.size_text))+'</td><td class="mono">'+esc(e.mtime_text)+'</td><td class="actions">'+act+del+'</td></tr>';
                  }).join('');
                }
                function fileUp(){loadFiles(curRoot,curParent);}

                function refreshShot(){const i=$('shot');i.style.display='block';i.src='admin.php?action=shot&t='+Date.now();$('shotTip').style.display='none';}

                async function refreshStatus(){
                  const s=await j('admin.php?ajax=status&t='+Date.now());if(!s)return;
                  $('dot').className='dot'+(s.running?' ok':'');
                  $('stateText').textContent=s.running?'监听中':'未启动监听';
                  $('stRun').textContent=s.running?'运行中':'已停止';
                  $('stPort').textContent=s.port||s.port_cfg||'—';
                  $('stIp').textContent=s.ip||'—';
                  $('stMsg').textContent=(s.messages||0)+' 条';
                  $('stUptime').textContent=human(s.uptime_ms);
                  $('stBattery').textContent=(s.battery>=0?s.battery+'%':'—')+(s.charging?' · 充电中':'')+(s.screen_on?' · 亮屏':' · 熄屏');
                  $('stStorage').textContent=(s.storage?s.storage.free_text+' / '+s.storage.total_text:'—');
                  $('stOverlay').textContent=s.overlay?'运行中':'未开启';
                  $('stGuard').textContent=s.guard?'运行中':'未运行';
                  badge('bOverlay',s.overlay,'运行中','未开启');
                  badge('bNotif',s.notif,'已授权','未授权');
                  badge('bAllFiles',s.all_files,'已开启','未开启');
                  badge('bOverlayPerm',s.overlay_perm,'已授权','未授权');
                  badge('bBattery',s.battery_exempt,'已忽略','未设置');
                  badge('bAccess',s.accessibility,'已开启','未开启（可选）');
                  if(s.shizuku){const z=$('bShizuku');z.textContent=s.shizuku.state;z.className='badge '+(s.shizuku.granted?'ok':'warnb');}
                }

                async function loadChats(){
                  const q=encodeURIComponent($('chatQ').value||'');
                  const d=await j('admin.php?ajax=chats&q='+q+'&limit=150&t='+Date.now());if(!d||!d.ok)return;
                  const b=$('chatBody');
                  if(!d.messages.length){b.innerHTML='<tr><td colspan=6 class="muted">没有匹配的消息</td></tr>';return;}
                  b.innerHTML=d.messages.map(function(m){
                    const tags=(m.self?'<span class="badge ok">本机</span> ':'')+(m.blocked?'<span class="badge bad">屏蔽</span> ':'')+(m.keywords&&m.keywords.length?'<span class="badge warnb">'+esc(m.keywords.join(' / '))+'</span> ':'');
                    const del='<form method="post" action="admin.php" style="display:inline" onsubmit="return confirm(&quot;删除这条记录？&quot;)"><input type="hidden" name="action" value="deleteMessage"><input type="hidden" name="csrf" value="'+CSRF+'"><input type="hidden" name="id" value="'+esc(m.id)+'"><button class="btn danger small" type="submit">删除</button></form>';
                    return '<tr><td class="mono">'+esc(m.time)+'</td><td>'+esc(m.type)+'</td><td>'+esc(m.source)+'</td><td>'+esc(m.sender||'—')+'</td><td>'+tags+esc(m.text)+'</td><td>'+del+'</td></tr>';
                  }).join('');
                }

                async function refreshLogs(){
                  const d=await j('admin.php?ajax=logs&t='+Date.now());if(!d||!d.ok)return;
                  const b=$('logBody');const rows=d.entries.slice().reverse();
                  if(!rows.length){b.innerHTML='<tr><td colspan=5 class="muted">暂无日志</td></tr>';return;}
                  b.innerHTML=rows.map(function(e){return '<tr><td class="mono">'+esc(e.time)+'</td><td class="mono">'+esc(e.ip)+'</td><td class="mono">'+esc(e.method+' '+e.path)+'</td><td>'+esc(e.status)+'</td><td>'+esc(e.note)+'</td></tr>';}).join('');
                }

                let pick={x0:{{PICKX0}},y0:{{PICKY0}},x1:{{PICKX1}},y1:{{PICKY1}}};
                let pickDrag=false;
                function pickerReadInputs(){
                  const q=function(n){const el=document.querySelector('[name='+n+']');const v=el?parseFloat(el.value):NaN;return isNaN(v)?null:v;};
                  const a=q('rx0'),b=q('ry0'),c=q('rx1'),d=q('ry1');
                  if(a!=null&&b!=null&&c!=null&&d!=null){pick={x0:a,y0:b,x1:c,y1:d};}
                }
                function drawPick(){
                  const img=$('pickerImg'),box=$('pickerBox');
                  if(!img||!box)return;
                  const iw=img.clientWidth,ih=img.clientHeight;
                  if(iw<2||ih<2)return;
                  box.style.display='block';
                  box.style.left=(pick.x0*iw)+'px';box.style.top=(pick.y0*ih)+'px';
                  box.style.width=Math.max(2,(pick.x1-pick.x0)*iw)+'px';
                  box.style.height=Math.max(2,(pick.y1-pick.y0)*ih)+'px';
                }
                function pickerReady(){drawPick();$('pickerHint').textContent='拖动框选后点“应用框选”，再保存设置。';}
                function pickerFail(){const h=$('pickerHint');if(h)h.textContent='暂无画面：先回 App 启动监听，并让游戏保持前台。';}
                function pickerPoint(ev){
                  const img=$('pickerImg');const r=img.getBoundingClientRect();
                  const x=Math.max(0,Math.min(1,(ev.clientX-r.left)/Math.max(1,r.width)));
                  const y=Math.max(0,Math.min(1,(ev.clientY-r.top)/Math.max(1,r.height)));
                  return {x:x,y:y};
                }
                function beginPick(ev){
                  const p=pickerPoint(ev);pick={x0:p.x,y0:p.y,x1:p.x,y1:p.y};pickDrag=true;drawPick();
                  if(ev.preventDefault)ev.preventDefault();
                }
                function movePick(ev){
                  if(!pickDrag)return;const p=pickerPoint(ev);
                  pick.x1=Math.max(pick.x0+0.01,Math.min(1,p.x));
                  pick.y1=Math.max(pick.y0+0.01,Math.min(1,p.y));
                  drawPick();if(ev.preventDefault)ev.preventDefault();
                }
                function endPick(){pickDrag=false;}
                const rp=$('regionPicker');
                if(rp){rp.addEventListener('pointerdown',beginPick);rp.addEventListener('pointermove',movePick);rp.addEventListener('pointerup',endPick);rp.addEventListener('pointercancel',endPick);}
                function applyPicker(){
                  const set=function(n,v){const el=document.querySelector('[name='+n+']');if(el)el.value=v.toFixed(2);};
                  set('rx0',pick.x0);set('ry0',pick.y0);set('rx1',pick.x1);set('ry1',pick.y1);
                  const sel=document.querySelector('select[name=regionPreset]');if(sel)sel.value='2';
                  $('customRegion').style.display='block';$('pickerHint').textContent='已应用，记得点下方“保存全部设置”。';
                }
                function resetPicker(){pick={x0:.02,y0:.11,x1:.50,y1:.89};drawPick();applyPicker();$('pickerHint').textContent='已恢复默认中间区，记得保存设置。';}
                function refreshPicker(){const img=$('pickerImg');if(!img)return;img.style.display='block';img.src='admin.php?action=shot&t='+Date.now();setTimeout(function(){if(img.complete)pickerReady();},500);}
                window.addEventListener('resize',drawPick);
                const params=new URLSearchParams(location.search);
                if(params.get('tab')){showTab(params.get('tab'));}
                if(params.get('q')){$('chatQ').value=params.get('q');}
                refreshStatus();refreshShot();
                setInterval(refreshStatus,3000);
                setInterval(function(){if(document.querySelector('#tab-logs.active'))refreshLogs();},5000);
                setInterval(function(){if(document.querySelector('#tab-files.active')&&$('fileAuto').checked)loadFiles(curRoot,curPath);},5000);
                setInterval(refreshShot,20000);
                </script></body></html>
                """;

        return tpl.replace("{{CSS}}", CSS)
                .replace("{{NOTICE}}", noticeHtml)
                .replace("{{DOT}}", running ? "ok" : "")
                .replace("{{STATE}}", running ? "监听中" : "未启动监听")
                .replace("{{CSRF}}", csrf)
                .replace("{{RUN}}", running ? "运行中" : "已停止")
                .replace("{{PORT}}", String.valueOf(port))
                .replace("{{IP}}", Util.htmlEscape(ipText))
                .replace("{{MSG}}", String.valueOf(ChatStore.get().size()))
                .replace("{{UPTIME}}", uptime > 0 ? Util.humanDuration(uptime) : "—")
                .replace("{{ADMIN_URL}}", Util.htmlEscape(adminUrl))
                .replace("{{API_URL}}", Util.htmlEscape(apiUrl))
                .replace("{{QUICK}}", quick)
                .replace("{{T}}", String.valueOf(System.currentTimeMillis()))
                .replace("{{MAXMSG}}", String.valueOf(cfg.maxMessages()))
                .replace("{{INTERVAL}}", String.valueOf(cfg.captureInterval()))
                .replace("{{REQKEY}}", cfg.requireKey() ? " checked" : "")
                .replace("{{APIKEY}}", Util.htmlEscape(cfg.apiKey()))
                .replace("{{SELF_NAME}}", Util.htmlEscape(cfg.selfName()))
                .replace("{{INCLUDE_KEYWORDS}}", Util.htmlEscape(cfg.includeKeywords()))
                .replace("{{BLOCK_KEYWORDS}}", Util.htmlEscape(cfg.blockKeywords()))
                .replace("{{FIELDS}}", fields)
                .replace("{{REGION_OPTIONS}}", regionOptions(cfg.regionPreset()))
                .replace("{{REGION_DISPLAY}}", regionDisplay)
                .replace("{{PICKX0}}", fmt(rr[0]))
                .replace("{{PICKY0}}", fmt(rr[1]))
                .replace("{{PICKX1}}", fmt(rr[2]))
                .replace("{{PICKY1}}", fmt(rr[3]))
                .replace("{{RX0}}", fmt(rr[0]))
                .replace("{{RY0}}", fmt(rr[1]))
                .replace("{{RX1}}", fmt(rr[2]))
                .replace("{{RY1}}", fmt(rr[3]))
                .replace("{{SYSTEM}}", cfg.includeSystem() ? " checked" : "")
                .replace("{{OCRENHANCE}}", cfg.ocrEnhance() ? " checked" : "")
                .replace("{{SAVEHISTORY}}", cfg.saveHistory() ? " checked" : "")
                .replace("{{LOGS}}", cfg.logsEnabled() ? " checked" : "")
                .replace("{{KEEPSCREEN}}", cfg.keepScreenOn() ? " checked" : "")
                .replace("{{OVERLAY}}", cfg.overlayEnabled() ? " checked" : "")
                .replace("{{AUTOSTART}}", cfg.autoStartHttp() ? " checked" : "")
                .replace("{{KEEPALIVE}}", cfg.keepAlive() ? " checked" : "")
                .replace("{{EXAMPLES}}", Util.htmlEscape(examples))
                .replace("{{ROOTS}}", roots)
                .replace("{{PERM_BUTTONS}}", permButtons)
                .replace("{{SHIZUKU_STATE}}", Util.htmlEscape(shizukuState))
                .replace("{{SHIZUKU_BUTTONS}}", shizukuBtns)
                .replace("{{CHAT_CLEAR}}", chatClear)
                .replace("{{INIT_ROOT}}", FileBrowser.ROOT_INTERNAL);
    }

    private static String stat(String k, String v) {
        return "<div class=\"stat\"><div class=\"k\">" + Util.htmlEscape(k) + "</div><div class=\"v\">" + Util.htmlEscape(v) + "</div></div>";
    }

    private static String fmt(float f) {
        return String.format(java.util.Locale.US, "%.2f", f);
    }

    private static String checkBox(String name, String label, boolean checked) {
        return "<div class=\"check\" style=\"flex:1\"><input type=\"checkbox\" id=\"" + name + "\" name=\"" + name + "\" value=\"1\""
                + (checked ? " checked" : "") + "><label for=\"" + name + "\" style=\"margin:0\">" + Util.htmlEscape(label) + "</label></div>";
    }

    private static String regionOptions(int selected) {
        String[] names = {"展开聊天（中间内容区，排除顶栏/输入栏）", "整屏识别（自动过滤）", "自定义区域（可拖拽框选）"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            sb.append("<option value=\"").append(i).append("\"").append(i == selected ? " selected" : "").append(">")
                    .append(Util.htmlEscape(names[i])).append("</option>");
        }
        return sb.toString();
    }

    private static String rootOptions(android.content.Context context) {
        StringBuilder sb = new StringBuilder();
        FileBrowser fb = new FileBrowser(context);
        String[] keys = {FileBrowser.ROOT_INTERNAL, FileBrowser.ROOT_APP_EXT, FileBrowser.ROOT_APP_INT};
        for (String k : keys) {
            File f = fb.root(k);
            sb.append("<option value=\"").append(k).append("\">").append(FileBrowser.rootLabel(k))
                    .append(" · ").append(Util.htmlEscape(f == null ? "" : f.getAbsolutePath())).append("</option>");
        }
        return sb.toString();
    }

    private static String postButton(String action, String csrf, String label, String cls) {
        return postButton(action, csrf, label, cls, null, null);
    }

    private static String postButton(String action, String csrf, String label, String cls, String extraName, String extraValue) {
        StringBuilder sb = new StringBuilder();
        sb.append("<form method=\"post\" action=\"admin.php\" style=\"display:inline\">")
                .append("<input type=\"hidden\" name=\"action\" value=\"").append(action).append("\">")
                .append("<input type=\"hidden\" name=\"csrf\" value=\"").append(csrf).append("\">");
        if (extraName != null) {
            sb.append("<input type=\"hidden\" name=\"").append(extraName).append("\" value=\"")
                    .append(Util.htmlEscape(extraValue)).append("\">");
        }
        sb.append("<button class=\"btn ").append(cls).append("\" type=\"submit\">")
                .append(Util.htmlEscape(label)).append("</button></form>");
        return sb.toString();
    }
}
