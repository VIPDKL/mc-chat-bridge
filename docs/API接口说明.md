# MC 聊天桥 v1.2.0 API 接口说明

> 适用版本：`1.2.0`（versionCode 3）　默认端口：`6486`　传输：HTTP/1.1　编码：UTF-8
>
> 这里的 `api.php` / `admin.php` 是手机 App 内置 HTTP 服务的路径名，不是 PHP 程序。

## 1. 基础地址

假设手机 IP 是 `192.168.1.50`，端口是 `6486`：

```text
http://192.168.1.50:6486/api.php
```

`/api` 与 `/api.php` 等价。手机和调用方必须在同一局域网，或调用方在手机热点下。

查看手机 IP：App 首页本机信息卡片，或后台“总览”。

## 2. 认证

后台设置里有两个独立的东西：

- **后台登录密码**：只用于 `/admin.php` 网页登录，不是 API 密钥。
- **API 密钥**：只用于 `/api.php`、`/download`、`/export`。

默认 `require_key=false`，API 不需要密钥即可读取。后台勾选“调用 api.php 必须携带密钥”后，必须用下面任意一种方式：

```http
GET /api.php?key=你的密钥
```

```http
X-API-Key: 你的密钥
```

```http
Authorization: Bearer 你的密钥
```

密钥可在后台“接口与识别 → API 密钥”查看、修改，或点“重新生成”。

> 安全提醒：不启用密钥时，同一 Wi‑Fi 下任何设备都能读聊天。家里 / 宿舍网络建议开启密钥；不要把这个端口映射到公网。

## 3. GET /api.php 参数

所有参数都是可选的，用 URL Query 传递。

| 参数 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `key` | string | 空 | API 密钥；也可用请求头 |
| `limit` | int | 后台 `maxMessages`（默认 50） | 返回条数，范围 1~1000 |
| `since_id` | long | -1 | 只返回 `id > since_id` 的消息；用于轮询 |
| `since_time` | long | -1 | 只返回 `time >= since_time` 的消息；小于 1e12 按“秒”自动乘 1000 |
| `q` | string | 空 | 在 `text + sender + raw` 里做不区分大小写的子串搜索 |
| `sender` | string | 空 | 发送者名子串，不区分大小写 |
| `type` | string | 空 | `chat` 只取玩家聊天；`system` 只取系统消息；其他值不筛选 |
| `self` | `1`/`0` | 空 | `1` 只看本机玩家；`0` 排除本机玩家；空为全部 |
| `keyword` | string | 空 | 只取 `keywords` 数组里包含该子串的消息，不区分大小写 |
| `blocked` | `1`/`true` | 空 | 默认不返回被屏蔽消息；传 `1` 才包含（不是“只返回屏蔽”） |
| `order` | `desc` | 空 | 默认按时间正序；`desc` 为最新在前 |
| `format` | string | 空 | `json`（默认）、`text`/`plain`、`csv`、`jsonl`/`ndjson` |
| `fields` | string | 后台字段开关 | 逗号分隔字段名，见第 5 节；未知字段返回 400 |
| `wrap` | `0` | 空 | `0` 时只返回裸数组 `[...]`，不返回 `ok/version/...` |
| `meta` | `0` | 空 | 与 `wrap=0` 等价；`meta=1` 不改变默认包装 |
| `pretty` | `1`/`true` | 空 | JSON 缩进美化 |
| `system` | `1` | 空 | 在包装 JSON 里附加 `system` 运行状态对象；`wrap=0` 时忽略 |

### 3.1 返回顺序与 limit

- 默认先按时间正序（旧→新），`limit` 取**最后 N 条**，即最新的 N 条。
- `order=desc` 时先倒序，`limit` 取**最前 N 条**，也是最新的 N 条，但输出顺序为新→旧。
- `since_id` / `since_time` 先过滤，再应用 `limit`。

轮询推荐：

1. 第一次 `GET /api.php?limit=1000` 拿全量；
2. 记住最后一条的 `id`；
3. 之后 `GET /api.php?since_id=上次最后id&limit=200`；
4. 返回为空就等 1~3 秒再查。

`id` 在清空记录或导入备份后可能重置，所以换设备 / 清空后要重新取一次基线。

### 3.2 type 判定

- `chat`：玩家聊天，通常是 `<昵称> 内容`、`[昵称] 内容`、`昵称: 内容`、`昵称 » 内容`；
- `system`：系统提示，如 `你已被给予 530 个胡萝卜`、`自动清理了 0 个超出上限的实体`、`XX 加入了游戏`。

OCR 与无障碍两种来源都会归到这两类。`source` 字段才是 `ocr` / `accessibility`。

## 4. 返回格式

### 4.1 默认包装 JSON

```json
{
  "ok": true,
  "name": "MC Chat Bridge",
  "version": "1.2.0",
  "time": "21:45:30",
  "timestamp": 1790000000000,
  "running": true,
  "port": 6486,
  "require_password": false,
  "count": 2,
  "messages": [
    {
      "id": 101,
      "time": "21:45:01",
      "timestamp": 1790000000000,
      "sender": "1257奥利给",
      "text": "大家好",
      "type": "chat",
      "self": true,
      "keywords": ["1257奥利给"]
    },
    {
      "id": 102,
      "time": "21:45:03",
      "timestamp": 1790000002000,
      "sender": "",
      "text": "你已被给予 530 个胡萝卜",
      "type": "system",
      "self": false,
      "keywords": ["胡萝卜"]
    }
  ]
}
```

说明：

- `running`：投屏监听是否在跑；不是 HTTP 是否在跑。
- `count`：本次返回的消息数。
- `require_password`：后台是否开启了 API 密钥。
- `system=1` 时额外多一个 `system` 对象，内容同 App 运行状态接口。

### 4.2 裸数组

```text
GET /api.php?wrap=0&limit=10
```

```json
[
  {"id": 1, "time": "21:45:01", "sender": "A", "text": "你好", "type": "chat", "self": false, "keywords": []}
]
```

裸数组不包含 `ok`、`version`、`system` 等元数据。

### 4.3 text / plain

```text
GET /api.php?format=text&limit=20
```

```text
21:45:01 <1257奥利给> 大家好
21:45:03 你已被给予 530 个胡萝卜
```

### 4.4 CSV

```text
GET /api.php?format=csv
```

- UTF-8 BOM 开头，Excel / WPS 直接打开中文不乱码；
- 列由 `fields` 决定；
- 响应头带 `Content-Disposition: attachment; filename="mc-chat.csv"`。

### 4.5 JSONL / NDJSON

```text
GET /api.php?format=jsonl
```

每行一个完整 JSON 消息对象，适合流式处理、日志采集。

## 5. 字段

默认字段（可在后台开关）：

```text
id, time, sender, text, type, self, keywords
```

完整字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 自增 ID，清空 / 导入后可能重排 |
| `time` | string + int | `time` 是 `HH:mm:ss`，同字段还会输出 `timestamp`（毫秒） |
| `sender` | string | 发送者昵称；系统消息通常为空 |
| `text` | string | 消息正文（已去掉 `<昵称>` 前缀） |
| `raw` | string | 原始识别行，含前缀；默认不输出 |
| `type` | string | `chat` 或 `system`；**无论 fields 怎么传都会带** |
| `source` | string | `ocr` 或 `accessibility`；默认不输出 |
| `self` | bool | 是否本机玩家 |
| `keywords` | array | 命中的检测关键词（含自动加入的本机名） |
| `blocked` | bool | 是否命中屏蔽词；默认不输出 |

`fields` 示例：

```text
GET /api.php?fields=id,time,sender,text,self
```

注意：

- `fields` 里写 `time` 会同时得到 `"time"` 和 `"timestamp"`；
- `type` 不能被去掉；
- 写未知字段会返回 400 `bad_fields`；
- 传空 `fields=` 时走后台字段开关，不表示“不要字段”。

## 6. 过滤组合示例

只看本机玩家：

```text
GET /api.php?self=1&limit=100
```

排除本机玩家：

```text
GET /api.php?self=0
```

搜索“钻石”，并只看玩家聊天：

```text
GET /api.php?q=钻石&type=chat&limit=200
```

按检测关键词过滤（不是全文搜索，只看 `keywords`）：

```text
GET /api.php?keyword=交易
```

包含被屏蔽消息：

```text
GET /api.php?blocked=1
```

只要系统消息：

```text
GET /api.php?type=system
```

从某条之后增量拉取：

```text
GET /api.php?since_id=12345&limit=200
```

按时间增量（秒）：

```text
GET /api.php?since_time=1790000000
```

按时间增量（毫秒）：

```text
GET /api.php?since_time=1790000000000
```

## 7. 错误码

| HTTP | body `error` | 原因 |
|---|---|---|
| 401 | `unauthorized` | 开了密钥但没带 / 带错 |
| 400 | `bad_fields` | `fields` 里有未知字段 |
| 200 | `ok:true` | 正常，即使 `messages` 为空 |

`format=csv` / `text` 出错时仍返回 JSON 错误，HTTP 状态码同上。

## 8. CORS 与浏览器调用

服务端对所有响应带：

```http
Access-Control-Allow-Origin: *
Access-Control-Allow-Methods: GET, POST, OPTIONS
Access-Control-Allow-Headers: X-API-Key, Authorization, Content-Type
```

所以局域网网页可以直接 `fetch`：

```javascript
const res = await fetch('http://192.168.1.50:6486/api.php?limit=20');
const data = await res.json();
console.log(data.messages);
```

带密钥：

```javascript
const res = await fetch('http://192.168.1.50:6486/api.php?limit=20', {
  headers: { 'X-API-Key': '你的密钥' }
});
```

> CORS 为 `*` 是为了方便局域网页面。若开启密钥，页面仍能读，是因为请求显式带了头；不要把密钥写进公开网页。

## 9. curl / Python / Node 示例

### curl

```bash
curl "http://192.168.1.50:6486/api.php?limit=20&pretty=1"
```

```bash
curl -H "X-API-Key: 你的密钥" \
  "http://192.168.1.50:6486/api.php?type=chat&limit=50"
```

### Python 轮询

```python
import time, requests

BASE = "http://192.168.1.50:6486/api.php"
KEY = "你的密钥"  # 没开密钥就传空
last_id = 0

while True:
    params = {"since_id": last_id, "limit": 200}
    headers = {"X-API-Key": KEY} if KEY else {}
    r = requests.get(BASE, params=params, headers=headers, timeout=5)
    r.raise_for_status()
    data = r.json()
    for m in data["messages"]:
        print(m["id"], m.get("sender"), m["text"])
        last_id = max(last_id, m["id"])
    time.sleep(1.5)
```

### Node.js

```javascript
const BASE = 'http://192.168.1.50:6486/api.php';
let lastId = 0;

async function poll() {
  const url = new URL(BASE);
  url.searchParams.set('since_id', lastId);
  url.searchParams.set('limit', '200');
  const res = await fetch(url);
  const data = await res.json();
  for (const m of data.messages) {
    console.log(m.id, m.sender, m.text);
    lastId = Math.max(lastId, m.id);
  }
}

setInterval(poll, 1500);
```

## 10. 后台网页接口（可选）

这些不是给普通玩家用的公开 API，需要 `/admin.php` 登录后的 Cookie，或 `download` / `export` 带 API 密钥。

| 地址 | 说明 |
|---|---|
| `GET /admin.php?ajax=status` | 首页运行状态 |
| `GET /admin.php?ajax=sys` | 系统 / 权限 / 电池 / 存储 |
| `GET /admin.php?ajax=preview` | 最新聊天预览 |
| `GET /admin.php?ajax=logs` | 访问日志 |
| `GET /admin.php?ajax=files&root=internal&path=` | 文件列表 |
| `GET /admin.php?ajax=shizuku` | Shizuku 状态 |
| `GET /admin.php?ajax=chats&q=&limit=150` | 后台聊天记录，limit 最大 300 |
| `GET /admin.php?action=shot` | 当前截屏 JPEG |
| `GET /export?format=csv` | 导出全部聊天 CSV |
| `GET /export?format=json` | 导出全部聊天 JSON |
| `GET /export?format=txt` | 导出 TXT |
| `GET /export?format=backup` | 导出完整备份 JSON |
| `GET /download?root=internal&path=DCIM/Camera/a.jpg` | 下载文件 |

`root` 取值：

- `internal`：`/storage/emulated/0`
- `app_ext`：`/storage/emulated/0/Android/data/com.mc.chatbridge/files`
- `app_int`：`/data/data/com.mc.chatbridge/files`

`/download` / `/export` 的认证：后台登录 Cookie，或 `?key=API密钥`（不是后台密码）。

## 11. 数据与配置边界

- 聊天最多 1000 条；API 单次最多取 1000 条。
- `maxMessages` 是默认条数，范围 1~1000。
- 识别间隔范围 300~20000 毫秒，默认 900。
- 端口范围 1024~65535，默认 6486。
- 裁剪比例范围 0~1；默认 `0.02,0.11,0.50,0.89`。
- 后台密码 6~64 位。
- 导入备份 POST body 上限 4MB。
- 清空 / 导入后 `id` 会重排；不要长期用 `id` 做跨备份的唯一键。
- API 读的是**当前内存 + 持久化历史**，不是实时 socket；延迟取决于识别间隔（默认约 1 秒）。
- 被屏蔽消息默认不返回，因此 API 的 `id` 可能出现跳跃，这是正常的。

## 12. 常见对接问题

**Q：`running` 是 false，但 HTTP 能访问？**
HTTP 和投屏监听是两个服务。`running=false` 表示没在截屏识别，API 仍可读历史。要新消息，回 App 点“开始监听”。

**Q：一直返回旧消息？**
用 `since_id` 前先确认 `id` 没因清空 / 导入重置。重新拉一次全量，重置 `last_id`。

**Q：`q=钻石` 搜不到，但消息里明明有？**
`q` 是服务端对 `text+sender+raw` 的子串搜索，不区分大小写；如果 OCR 把“钻石”识别成“钻 石”或错字，就搜不到。用 `keyword` 只能匹配已写入 `keywords` 的词，也不能修复 OCR 错字。

**Q：`sender` 为什么空？**
系统消息没有发送者；OCR 也可能把玩家行识别成无前缀文本。看 `raw` 和 `type` 判断。

**Q：能 POST 发消息进游戏吗？**
不能。本 App 只读屏幕，不向游戏注入输入，也不修改游戏。

**Q：能跨公网吗？**
不做内网穿透。需要远程访问请自己用可信的 VPN / 组网工具，并先开启 API 密钥和强后台密码。

---

完整使用步骤、裁剪校准、保活限制见 `使用说明.md`。
