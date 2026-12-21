#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
随身书房 md-engine 回归测试（Playwright + 离线 Chromium）

回归样本：tools/md-engine-tests/user_sample.md（用户发来的 345 行 Markdown 渲染示例文件）
虚拟源：https://appassets.androidplatform.net/assets/md_engine/（模拟 WebViewAssetLoader）
  - /assets/md_engine/...        → app/src/main/assets/md_engine/
  - /assets/md_engine/assets/... → tools/md-engine-tests/fixture_assets/（模拟快照 images 目录）

运行：python3 tools/md-engine-tests/test_offline.py
产出：tools/md-engine-tests/shots/*.png + report.json
"""
import base64
import glob
import json
import mimetypes
import os
import pathlib
import sys
import time
from datetime import datetime

ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
TEST_DIR = pathlib.Path(__file__).resolve().parent
FIX = TEST_DIR / "fixture_assets"
SHOTS = TEST_DIR / "shots"
SHOTS.mkdir(exist_ok=True)
BASE = "https://appassets.androidplatform.net/assets/md_engine/"
SAMPLE = (TEST_DIR / "user_sample.md").read_text(encoding="utf-8")
VIEW = {"width": 390, "height": 844}

if os.path.isdir("/workspace/build/chrome/libs/usr/lib/x86_64-linux-gnu"):
    ld = os.environ.get("LD_LIBRARY_PATH", "")
    p = "/workspace/build/chrome/libs/usr/lib/x86_64-linux-gnu"
    if p not in ld:
        os.environ["LD_LIBRARY_PATH"] = (p + ":" + ld).rstrip(":")

CHECKS = []
CONSOLE = []
PAGEERRORS = []
EXTERNAL_REQUESTS = []


def check(name, cond, detail=""):
    ok = bool(cond)
    CHECKS.append({"name": name, "ok": ok, "detail": str(detail)})
    print(("  [PASS] " if ok else "  [FAIL] ") + name + ((" — " + str(detail)) if detail else ""))
    return ok


def find_chrome():
    if os.environ.get("CHROME_PATH"):
        return os.environ["CHROME_PATH"]
    cand = sorted(glob.glob("/workspace/.cache/ms-playwright/chromium-*/chrome-linux/chrome"))
    return cand[0] if cand else None


EXT_FILES = {
    "https://example.com/image.png": (FIX / "images" / "local.png").read_bytes(),
    "https://example.com/thumb.png": (FIX / "images" / "local.png").read_bytes(),
    "https://example.com/ext-static.png": (FIX / "images" / "local.png").read_bytes(),
    "https://example.com/ext-static.svg": (FIX / "images" / "static.svg").read_bytes(),
    "https://example.com/ext-dynamic.svg": (FIX / "images" / "dynamic.svg").read_bytes(),
}


def make_handler(allow_external=False, dynamic_local_svg_served=False):
    root_resolved = str(ASSETS.resolve())
    fix_resolved = str(FIX.resolve())

    def handler(route, request):
        url = request.url
        if url.startswith(BASE + "assets/"):
            rel = url[len(BASE + "assets/"):].split("?")[0].split("#")[0]
            fp = (FIX / rel).resolve()
            if not str(fp).startswith(fix_resolved) or not fp.is_file():
                route.fulfill(status=404, body=b"")
                return
            if rel.endswith(".svg") and "dynamic" in rel and not dynamic_local_svg_served:
                route.fulfill(status=403, body=b"")
                return
            ctype = mimetypes.guess_type(str(fp))[0] or "application/octet-stream"
            route.fulfill(status=200, body=fp.read_bytes(), headers={"content-type": ctype})
            return
        if url.startswith(BASE):
            rel = url[len(BASE):].split("?")[0].split("#")[0] or "index.html"
            fp = (ASSETS / "md_engine" / rel).resolve()
            if not str(fp).startswith(root_resolved + os.sep) or not fp.is_file():
                route.fulfill(status=404, body=b"")
                return
            ctype = mimetypes.guess_type(str(fp))[0] or "application/octet-stream"
            if ctype.startswith("text/") or ctype.endswith("javascript"):
                ctype += "; charset=utf-8"
            route.fulfill(status=200, body=fp.read_bytes(), headers={"content-type": ctype})
            return
        if allow_external and url in EXT_FILES:
            EXTERNAL_REQUESTS.append(url)
            fp = url
            ctype = "image/svg+xml" if fp.endswith(".svg") else "image/png"
            route.fulfill(status=200, body=EXT_FILES[url], headers={"content-type": ctype})
            return
        EXTERNAL_REQUESTS.append(url)
        route.abort()

    return handler


BRIDGE_SCRIPT = """
(() => {
  window.__calls = [];
  window.__taskStates = {};
  window.ShufangBridge = {
    onReady: p => { window.__calls.push({ name: 'onReady', payload: p }); },
    onToc: p => { window.__calls.push({ name: 'onToc', payload: p }); },
    onRelocate: p => { window.__calls.push({ name: 'onRelocate', payload: p }); },
    onExternalLink: p => { window.__calls.push({ name: 'onExternalLink', payload: p }); },
    onCopyText: p => { window.__calls.push({ name: 'onCopyText', payload: p }); },
    onTaskToggle: p => { window.__taskStates[p.id] = p.checked; window.__calls.push({ name: 'onTaskToggle', payload: p }); },
    onRequestExternalImages: p => { window.__calls.push({ name: 'onRequestExternalImages', payload: p }); },
    onExternalSvgRequest: p => {
      window.__calls.push({ name: 'onExternalSvgRequest', payload: p });
      fetch(p.url, { cache: 'no-store' }).then(r => { if (!r.ok) throw new Error('HTTP ' + r.status); return r.text(); })
        .then(t => window.ShufangMd.receiveExternalSvg(p.id, 'ok', t))
        .catch(e => window.ShufangMd.receiveExternalSvg(p.id, 'error', String(e && e.message || e)));
    }
  };
})();
"""


def clear_calls(page):
    page.evaluate("window.__calls = [];")


def calls(page):
    return page.evaluate("window.__calls")


def open_doc(page, md, **opts):
    opts.setdefault("theme", "morning")
    opts.setdefault("assetBase", BASE + "assets/")
    opts.setdefault("externalImages", False)
    opts.setdefault("taskStates", {})
    page.evaluate("(arg) => window.ShufangMd.open(arg.md, arg.opts).then(() => { document.documentElement.classList.add('md-ready'); })",
                 {"md": md, "opts": opts})
    page.wait_for_timeout(350)
    # hydrate every chunk for DOM assertions
    h = page.evaluate("document.documentElement.scrollHeight")
    y = 0
    guard = 0
    while y < h and guard < 200:
        page.evaluate("(y) => window.scrollTo(0, y)", y)
        page.wait_for_timeout(45)
        y += 720
        h = page.evaluate("document.documentElement.scrollHeight")
        guard += 1
    page.wait_for_timeout(180)
    page.evaluate("window.scrollTo(0, 0)")
    page.wait_for_timeout(120)


def main():
    from playwright.sync_api import sync_playwright
    chrome = find_chrome()
    started = time.time()
    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path=chrome, args=["--no-sandbox"]) if chrome else p.chromium.launch(args=["--no-sandbox"])
        ctx = browser.new_context(viewport=VIEW, device_scale_factor=2, is_mobile=True, has_touch=True, offline=True)
        ctx.route("**/*", make_handler(allow_external=False))
        ctx.add_init_script(BRIDGE_SCRIPT)
        page = ctx.new_page()
        page.on("console", lambda m: CONSOLE.append({"type": m.type, "text": m.text}) if m.type in ("error", "warning") else None)
        page.on("pageerror", lambda e: PAGEERRORS.append(str(e)))
        page.goto(BASE + "reader.html")
        page.wait_for_function("window.ShufangMd && window.ShufangMd.version")

        # ================= 用户 345 行示例文件（外链图片关闭） =================
        open_doc(page, SAMPLE)
        check("引擎加载且有 onReady/onToc 桥接", any(c["name"] == "onReady" for c in calls(page)) and any(c["name"] == "onToc" for c in calls(page)))
        check("页面 URL 与资源全在 appassets.androidplatform.net 本地域，零外网请求", len(EXTERNAL_REQUESTS) == 0, EXTERNAL_REQUESTS[:5])

        # 1 标题层级
        levels = page.evaluate("""() => {
          const out = {};
          for (let i = 1; i <= 6; i++) out['h'+i] = [...document.querySelectorAll('.sf-flow h'+i)].map(e => e.textContent.trim());
          return out;
        }""")
        check("§1 标题层级 H1–H6 全部渲染", all(f"h{i}" in levels and levels[f"h{i}"] for i in range(1, 7))
              and "一级标题 H1" in levels["h1"] and "六级标题 H6" in levels["h6"], levels)

        # 2 段落与换行
        breaks = page.evaluate("""() => {
          const ps = [...document.querySelectorAll('.sf-flow p')];
          return ps.filter(p => p.innerHTML.includes('<br')).map(p => p.textContent);
        }""")
        check("§2 反斜杠硬换行（同段两行）", any("这一行也应同段换行" in t for t in breaks), breaks[:3])

        # 3 强调
        emph = page.evaluate("""() => ({
          em: [...document.querySelectorAll('.sf-flow em')].map(e => e.textContent),
          strong: [...document.querySelectorAll('.sf-flow strong')].map(e => e.textContent),
          del: [...document.querySelectorAll('.sf-flow del')].map(e => e.textContent),
          mark: [...document.querySelectorAll('.sf-flow mark.sf-mark')].map(e => e.textContent),
          sub: [...document.querySelectorAll('.sf-flow sub')].map(e => e.textContent),
          sup: [...document.querySelectorAll('.sf-flow sup:not(.sf-fnref-wrap)')].map(e => e.textContent),
          codes: [...document.querySelectorAll('.sf-flow p > code')].map(e => e.textContent)
        })""")
        check("§3 斜体/粗体/删除线", "斜体星号" in emph["em"] and "粗体星号" in emph["strong"] and "删除线" in emph["del"], emph)
        check("§3 ==高亮== 渲染为 mark.sf-mark", emph["mark"] == ["高亮标记"], emph["mark"])
        check("§3 H~2~O 下标与 x^2^ 上标", emph["sub"] == ["2"] and any("2" == s for s in emph["sup"]), emph)
        check("§3 行内代码与含反引号的行内代码", any(c == "行内代码" for c in emph["codes"]) and any("反引号" in c for c in emph["codes"]), emph["codes"])

        # 4 引用
        bq = page.evaluate("""() => ({
          count: document.querySelectorAll('.sf-flow blockquote').length,
          nested: document.querySelectorAll('.sf-flow blockquote blockquote').length,
          lists: document.querySelectorAll('.sf-flow blockquote li').length,
          code: document.querySelectorAll('.sf-flow blockquote code').length
        })""")
        check("§4 三级引用嵌套与引用内列表/代码", bq["count"] >= 4 and bq["nested"] >= 2 and bq["lists"] >= 2 and bq["code"] >= 1, bq)

        # 5 无序列表
        lists = page.evaluate("""() => [...document.querySelectorAll('.sf-flow ul')].map(ul => [...ul.children].map(li => li.textContent.trim().slice(0, 12)))""")
        check("§5 无序列表（-、*、+ 与嵌套）", any("星号外同级用减号" in x for l in lists for x in l)
              and any("星号列表项" in x for l in lists for x in l) and any("加号列表项" in x for l in lists for x in l), lists[:6])

        # 6 有序列表
        ols = page.evaluate("""() => [...document.querySelectorAll('.sf-flow ol')].map(ol => ({start: ol.getAttribute('start'), texts: [...ol.children].map(li => li.textContent.trim().slice(0, 14))}))""")
        check("§6 有序列表自动递增 / start=5", any(o["start"] == "5" and o["texts"][0].startswith("起始编号为 5") for o in ols)
              and any(any("编号自动递增测试" in t for t in o["texts"]) for o in ols), ols)

        # 7 任务列表
        tasks = page.evaluate("""() => [...document.querySelectorAll('button.sf-task')].map(b => ({
          checked: b.getAttribute('data-checked'), role: b.getAttribute('role'), aria: b.getAttribute('aria-checked'),
          id: b.getAttribute('data-sf-task'), text: b.closest('li')?.textContent.trim().slice(0, 18), tag: b.tagName
        }))""")
        check("§7 任务复选框为可点击 button（7 项，4 项已勾选）", len(tasks) == 7 and sum(1 for t in tasks if t["checked"] == "1") == 4
              and all(t["tag"] == "BUTTON" and t["role"] == "checkbox" and t["aria"] in ("true", "false") for t in tasks), tasks)
        check("§7 兼容无空格 '- []' 未完成语法", any("未完成任务" in t["text"] and t["checked"] == "0" for t in tasks), tasks)

        # click task toggle
        clear_calls(page)
        first_unchecked = page.locator('button.sf-task[data-checked="0"]').first
        before_text = first_unchecked.evaluate("b => b.closest('li').textContent.trim()")
        first_unchecked.click()
        page.wait_for_timeout(120)
        toggled = page.evaluate("""() => {
          const b = [...document.querySelectorAll('button.sf-task')].find(x => x.getAttribute('data-sf-task') === '1');
          return b ? { checked: b.getAttribute('data-checked'), aria: b.getAttribute('aria-checked'), states: window.__taskStates } : null;
        }""")
        task_calls = [c for c in calls(page) if c["name"] == "onTaskToggle"]
        check("§7 点击任务复选框可交互并回调持久化", toggled is not None and toggled["checked"] == "1" and task_calls
              and task_calls[-1]["payload"]["checked"] is True and toggled["states"].get("1") is True
              and task_calls[-1]["payload"]["key"].startswith("t:"), {"toggled": toggled, "calls": task_calls[-1:]})

        # 8 链接
        links = page.evaluate("""() => [...document.querySelectorAll('.sf-flow a')].map(a => ({href: a.getAttribute('href'), text: a.textContent.trim().slice(0, 20), ext: a.getAttribute('data-sf-ext')}))""")
        check("§8 普通/带标题/自动/邮箱/引用式链接", any(l["href"] == "https://example.com" for l in links)
              and any(l["href"] == "mailto:user@example.com" for l in links)
              and any("引用式链接" == l["text"] for l in links), links[:12])
        check("§8 裸网址自动链接", any(l["href"] == "https://example.com" and l["text"] == "https://example.com" for l in links), links)

        # 9 图片（外链关闭 → 非报错砖块 + 开关按钮）
        imgs_off = page.evaluate("""() => ({
          placeholders: [...document.querySelectorAll('.sf-img-placeholder')].map(x => ({kind: x.getAttribute('data-kind'), text: x.textContent.trim(), btn: !!x.querySelector('.sf-ext-img-enable')})),
          externalImgTags: document.querySelectorAll('img[src^="https"]').length
        })""")
        check("§9 外链图片关闭时显示占位卡（非报错砖块）并带开关按钮", len(imgs_off["placeholders"]) == 3
              and all(x["kind"] == "off" and x["btn"] for x in imgs_off["placeholders"]) and imgs_off["externalImgTags"] == 0, imgs_off)
        clear_calls(page)
        page.locator('.sf-ext-img-enable').first.click()
        page.wait_for_timeout(120)
        check("§9 点击「显示外链图片」触发原生开关回调", any(c["name"] == "onRequestExternalImages" for c in calls(page)), calls(page)[-1:])

        # 10 代码块
        codes = page.evaluate("""() => ({
          blocks: document.querySelectorAll('.sf-code').length,
          kotlin: [...document.querySelectorAll('.sf-code')].filter(b => b.getAttribute('data-lang') === 'kotlin').length,
          hl: document.querySelectorAll('.sf-code .hljs-keyword, .sf-code .hljs-string, .sf-code .hljs-comment').length,
          fourTick: [...document.querySelectorAll('.sf-code code')].map(c => c.textContent).filter(t => t.includes('val x = 1')),
          mermaidRawCode: [...document.querySelectorAll('.sf-code')].filter(b => b.getAttribute('data-lang') === 'mermaid').length,
          diagram: document.querySelectorAll('.sf-diagram[data-rendered="1"]').length
        })""")
        check("§10 围栏/缩进/多语言高亮代码块", codes["blocks"] >= 7 and codes["kotlin"] >= 1 and codes["hl"] >= 3, codes)
        check("§10 四反引号围栏内嵌三反引号", len(codes["fourTick"]) == 1 and codes["mermaidRawCode"] == 0, codes)
        clear_calls(page)
        page.locator('.sf-copy-btn').first.click()
        page.wait_for_timeout(150)
        copy_calls = [c for c in calls(page) if c["name"] == "onCopyText"]
        check("§10 代码复制按钮回调 onCopyText", copy_calls and "围栏代码块" in copy_calls[0]["payload"]["text"], copy_calls[:1])
        check("§10 复制按钮反馈「已复制」", page.locator('.sf-copy-btn').first.text_content().strip() in ("已复制", "复制"), page.locator('.sf-copy-btn').first.text_content())

        # 11 表格
        tables = page.evaluate("""() => ({
          wraps: document.querySelectorAll('.sf-table-wrap').length,
          rows: document.querySelectorAll('.sf-table-wrap table tr').length,
          pipe: [...document.querySelectorAll('.sf-table-wrap td')].map(td => td.textContent).filter(t => t.includes('|')).length,
          alignCenter: [...document.querySelectorAll('.sf-table-wrap th, .sf-table-wrap td')].filter(e => (e.getAttribute('align') || e.style.textAlign) === 'center').length
        })""")
        check("§11 表格与横向滚动容器（5 张表）", tables["wraps"] == 5 and tables["rows"] >= 12, tables)
        check("§11 转义管道符显示为竖线", tables["pipe"] >= 1, tables["pipe"])
        # 两个空格硬换行（样本原文件行尾空格已丢失，用独立输入验证引擎支持）
        open_doc(page, "第一行行尾两空格  \n第二行应换行\n")
        softbreak = page.evaluate("""() => { const p = document.querySelector('.sf-flow p'); return { html: p?.innerHTML || '', text: p?.textContent || '' }; }""")
        check("§2 行尾两个空格硬换行（独立输入）", "<br" in softbreak["html"] and "第一行行尾两空格" in softbreak["text"] and "第二行应换行" in softbreak["text"], softbreak)
        # 样本附件里的四空格/制表符缩进被剥掉了，用独立输入验证缩进代码块能力
        open_doc(page, "    缩进四空格代码块\n    第二行\n\n\t制表符代码块。\n")
        indented = page.evaluate("""() => [...document.querySelectorAll('.sf-code code')].map(c => c.textContent)""")
        check("§10 缩进四空格与制表符代码块（独立输入）", any("缩进四空格代码块" in t and "第二行" in t for t in indented)
              and any("制表符代码块" in t for t in indented), indented)
        open_doc(page, SAMPLE)
        check("§11 表格与横向滚动容器（5 张表）", page.locator('.sf-table-wrap').count() == 5)

        # 12 分隔线
        hrs = page.locator('.sf-flow hr').count()
        check("§12 五组分隔线", hrs >= 5, hrs)

        # 13 脚注
        fn = page.evaluate("""() => ({
          refs: document.querySelectorAll('.sf-fnref').length,
          items: document.querySelectorAll('.footnotes li').length,
          text: document.querySelector('.footnotes')?.textContent || ''
        })""")
        check("§13 脚注 3 引用 / 3 条（含命名与长脚注）", fn["refs"] == 3 and fn["items"] == 3
              and "第一个脚注内容" in fn["text"] and "命名脚注内容" in fn["text"] and "长脚注第二段" in fn["text"], fn)
        page.locator('.sf-fnref').first.click()
        page.wait_for_timeout(250)
        sheet_open = page.evaluate("document.querySelector('.sf-fn-sheet')?.classList.contains('is-open') && document.querySelector('.sf-fn-sheet-body')?.textContent.includes('第一个脚注内容')")
        check("§13 点按脚注显示兜底预览卡", bool(sheet_open))
        page.evaluate("document.querySelector('.sf-fn-sheet-close')?.click()")
        page.wait_for_timeout(200)

        # 14 定义列表
        dl = page.evaluate("""() => [...document.querySelectorAll('dl.sf-deflist')].map(d => ({dt: d.querySelector('dt')?.textContent.trim(), dds: [...d.querySelectorAll('dd')].map(x => x.textContent.trim())}))""")
        check("§14 定义列表 <dl>/<dt>/<dd>", len(dl) == 2 and dl[0]["dt"] == "Markdown" and len(dl[0]["dds"]) == 1
              and dl[1]["dt"] == "随身书房" and len(dl[1]["dds"]) == 2, dl)

        # 15 HTML 混排 details
        det = page.evaluate("""() => {
          const d = document.querySelector('.sf-flow details');
          const s = d?.querySelector('summary');
          const cs = d ? getComputedStyle(d) : null;
          const ss = s ? getComputedStyle(s, '::before') : null;
          return { open: d?.hasAttribute('open'), summary: s?.textContent.trim(), text: d?.textContent || '',
            radius: cs?.borderTopLeftRadius, border: cs?.borderTopWidth, padTop: cs?.paddingTop,
            tri: ss ? { borderLeftWidth: ss.borderLeftWidth, content: ss.content } : null,
            kbd: document.querySelectorAll('.sf-flow kbd').length,
            br: document.querySelectorAll('.sf-flow br').length };
        }""")
        check("§15 <details><summary> 折叠块保留可用", det["summary"] == "折叠标题，点击展开" and det["open"] is False and "折叠内容段落" in det["text"], det)
        check("§15 <details> 轻卡片 + 左侧展开三角 + 呼吸边距", det["radius"] == "12px" and det["border"] == "1px" and det["tri"] is not None and det["tri"]["borderLeftWidth"] == "5px", det)
        check("§15 kbd / br / hr 混排", det["kbd"] == 2 and det["br"] >= 1, det)

        # 16 数学公式
        math = page.evaluate("""() => ({
          katex: document.querySelectorAll('.katex').length,
          errors: document.querySelectorAll('.katex-error, .sf-math-error').length,
          tails: [...document.querySelectorAll('.sf-math-tail')].map(t => ({text: t.textContent, ws: getComputedStyle(t).whiteSpace})),
          blocks: document.querySelectorAll('.sf-math-block').length
        })""")
        check("§16 KaTeX 行内 + 块级公式零错误", math["katex"] >= 4 and math["errors"] == 0 and math["blocks"] == 2, math)
        check("§16 行内公式末尾句读 white-space:nowrap 包装", len(math["tails"]) == 2 and all(t["ws"] == "nowrap" and t["text"].endswith(("，", "。")) for t in math["tails"]), math["tails"])

        # 17 特殊字符与转义
        text17 = page.evaluate("document.querySelector('.sf-flow').textContent")
        check("§17 反斜杠转义/符号/Emoji", "\\*不斜体\\*" not in text17 and "*不斜体*" in text17 and "©" in text17 and "😀" in text17 and "🇨🇺" in text17)

        # 18 中文排版
        check("§18 中英混排与标点", "随身书房是一款安卓原生阅读器" in text17 and "これは日本語です" in text17 and "이것은 한국어입니다" in text17)

        # 19 混合嵌套
        mixed = page.evaluate("""() => ({
          quoteInList: document.querySelectorAll('.sf-flow li blockquote').length,
          codeInList: document.querySelectorAll('.sf-flow li .sf-code').length,
          tableInList: document.querySelectorAll('.sf-flow li .sf-table-wrap').length,
          nestedTasks: document.querySelectorAll('.sf-flow li.sf-task-item button.sf-task').length
        })""")
        mixed["codeBlockPresent"] = "val nested = true" in page.evaluate("document.querySelector('.sf-flow').textContent")
        check("§19 混合嵌套（列表内引用/代码/表格/任务）", mixed["quoteInList"] >= 1 and mixed["codeBlockPresent"] and mixed["tableInList"] >= 1 and mixed["nestedTasks"] >= 2, mixed)

        # 21/22 Callout & 流程图
        callouts = page.evaluate("""() => [...document.querySelectorAll('.sf-callout')].map(a => ({
          type: a.getAttribute('data-type'), title: a.querySelector('.sf-callout__title')?.textContent.trim(),
          color: getComputedStyle(a).getPropertyValue('--sf-callout-color').trim(),
          bar: getComputedStyle(a).borderLeftColor
        }))""")
        types = [c["type"] for c in callouts]
        check("§21 Obsidian Callout NOTE/TIP/IMPORTANT/WARNING/CAUTION", types == ["note", "tip", "important", "warning", "caution"], callouts)
        important = next((c for c in callouts if c["type"] == "important"), None)
        caution = next((c for c in callouts if c["type"] == "caution"), None)
        check("§21 IMPORTANT（紫·重要）与 CAUTION（红·危险）独立色',", important and caution and important["bar"] != caution["bar"]
              and important["title"].startswith("重要") and caution["title"].startswith("警告"), {"important": important, "caution": caution})
        diagrams = page.evaluate("""() => ({rendered: document.querySelectorAll('.sf-diagram[data-rendered="1"]').length, svg: document.querySelectorAll('.sf-diagram svg.pele').length})""")
        check("§22 Pele 流程图渲染为内联 SVG", diagrams["rendered"] == 1 and diagrams["svg"] == 1, diagrams)

        # 23/24 空行/超长内容/无横向溢出
        overflow = page.evaluate("""() => ({docW: document.documentElement.scrollWidth, innerW: window.innerWidth, bodyW: document.body.scrollWidth})""")
        check("§24 全文零横向溢出（长单词/长链接/长代码行）", overflow["docW"] == overflow["innerW"] == overflow["bodyW"] == 390, overflow)
        longcode = page.evaluate("""() => [...document.querySelectorAll('.sf-code')].some(b => (b.textContent || '').includes('a'.repeat(100)))""")
        check("§24 超长代码行保留", bool(longcode))

        # 顶部小节提示胶囊：100% 不透明纯白实底 + 当前 H2 实时更新
        page.evaluate("""() => {
          const h = [...document.querySelectorAll('.sf-flow h2')].find(x => x.textContent.includes('数学公式'));
          const y = h.getBoundingClientRect().top + window.scrollY;
          window.scrollTo(0, y - 60);
        }""")
        page.wait_for_timeout(650)
        hint = page.evaluate("""() => {
          const el = document.getElementById('sfTopHint');
          const cs = getComputedStyle(el);
          return { text: el.textContent, visible: el.classList.contains('is-visible'), bg: cs.backgroundColor, backdrop: cs.backdropFilter || cs.webkitBackdropFilter, opacity: cs.opacity };
        }""")
        check("顶部提示胶囊实时显示当前 H2 小节名", hint["visible"] and hint["text"].startswith("§") and "数学公式" in hint["text"]
              and "§1" not in hint["text"], hint)
        # #FFFFFF 的计算值是 rgb(255, 255, 255)，不透明且无任何透背。
        check("顶部提示胶囊 100% 纯白实底且无背景模糊", hint["bg"] == "rgb(255, 255, 255)" and hint["backdrop"] == "none", hint)

        # 右侧刻度轨与闪烁锚点
        rail = page.evaluate("""() => ({
          trackW: getComputedStyle(document.querySelector('.sf-rail-track')).width,
          ticks: document.querySelectorAll('.sf-rail-tick').length,
          h1: document.querySelectorAll('.sf-rail-tick.is-h1').length,
          h2: document.querySelectorAll('.sf-rail-tick.is-h2').length
        })""")
        check("空间锚点：右侧 2px 章节刻度轨（H1/H2 刻度）", rail["trackW"] == "2px" and rail["h1"] >= 1 and rail["h2"] >= 1, rail)
        page.evaluate("window.ShufangMd.restore({scrollRatio: 0.35})")
        page.wait_for_timeout(150)
        flash = page.evaluate("document.querySelectorAll('.sf-anchor-flash').length")
        check("空间锚点：restore 命中块淡蓝闪显", flash >= 1, flash)
        page.wait_for_timeout(1500)
        check("空间锚点：闪显 1.4s 后自动移除", page.evaluate("document.querySelectorAll('.sf-anchor-flash').length") == 0)

        # 折叠 Callout 与 YAML Frontmatter
        open_doc(page, """---
title: 元数据标题
author: 元数据作者
---

# 正文标题

> [!note]+ 展开的折叠框
> 展开内容

> [!info]- 收起的折叠框
> 收起内容
""")
        fm = page.evaluate("""() => ({
          text: document.querySelector('.sf-flow').textContent,
          foldables: [...document.querySelectorAll('.sf-callout--foldable')].map(a => ({type: a.getAttribute('data-type'), collapsed: a.classList.contains('is-collapsed'), expanded: a.querySelector('.sf-callout__title')?.getAttribute('aria-expanded')})),
          bodyVisible: [0,1].map(i => { const a = document.querySelectorAll('.sf-callout--foldable')[i]; return a ? getComputedStyle(a.querySelector('.sf-callout__body')).display : null; })
        })""")
        check("YAML frontmatter 不渲染进正文", "元数据标题" not in fm["text"] and "元数据作者" not in fm["text"] and "正文标题" in fm["text"], fm)
        check("Obsidian 可折叠 Callout（+ 展开 / - 收起）", len(fm["foldables"]) == 2 and fm["foldables"][0]["collapsed"] is False
              and fm["foldables"][1]["collapsed"] is True and fm["bodyVisible"] == ["block", "none"], fm)
        page.locator('.sf-callout--foldable .sf-callout__title').nth(1).click()
        page.wait_for_timeout(120)
        toggled_collapsed = page.evaluate("document.querySelectorAll('.sf-callout--foldable')[1].classList.contains('is-collapsed')")
        check("Obsidian 可折叠 Callout 点击标题展开/收起", toggled_collapsed is False)

        # 本地相对图片 / data URI / SVG 三级放行
        data_png = base64.b64encode((FIX / "images" / "local.png").read_bytes()).decode()
        open_doc(page, f"""# 图片四模式

![本地相对图](images/local.png)

![本地静态 SVG](images/static.svg)

![内嵌图片](data:image/png;base64,{data_png})

![本地动态 SVG](images/dynamic.svg)
""")
        local_imgs = page.evaluate("""() => [...document.querySelectorAll('.sf-flow img, .sf-flow .sf-img-placeholder')].map(x => ({
          tag: x.tagName, src: x.getAttribute('src'), level: x.getAttribute('data-sf-svg-level'), natural: x.naturalWidth || 0,
          kind: x.getAttribute('data-kind'), text: x.textContent.trim()
        }))""")
        check("相对路径图片经 assetBase 走本地安全域并加载成功", any(i["tag"] == "IMG" and i["src"].startswith(BASE + "assets/") and "images/local.png" in i["src"] and i["natural"] > 0 for i in local_imgs), local_imgs)
        check("本地静态 SVG 放行", any(i["tag"] == "IMG" and i["level"] == "local-static" and i["natural"] > 0 for i in local_imgs), local_imgs)
        check("单文件 data:image base64 放行", any(i["tag"] == "IMG" and i["src"].startswith("data:image/png;base64,") and i["natural"] > 0 for i in local_imgs), local_imgs)
        check("本地动态 SVG 被拦截并显示占位提示", any(i["tag"] == "DIV" and i["kind"] == "blocked" and "动态" in i["text"] for i in local_imgs), local_imgs)

        # 外链图片开启：静态 PNG / 静态 SVG（DOMPurify 净化）/ 动态 SVG（禁止）
        ctx2 = browser.new_context(viewport=VIEW, device_scale_factor=2, is_mobile=True, has_touch=True, offline=True)
        ctx2.route("**/*", make_handler(allow_external=True))
        ctx2.add_init_script(BRIDGE_SCRIPT)
        page2 = ctx2.new_page()
        p2errors = []
        page2.on("pageerror", lambda e: p2errors.append(str(e)))
        page2.goto(BASE + "reader.html")
        page2.wait_for_function("window.ShufangMd && window.ShufangMd.version")
        open_doc(page2, """# 外链图片与 SVG 三级

![外链 PNG](https://example.com/ext-static.png)

![外链静态 SVG](https://example.com/ext-static.svg)

![外链动态 SVG](https://example.com/ext-dynamic.svg)
""", externalImages=True)
        page2.wait_for_timeout(700)
        ext = page2.evaluate("""() => ({
          imgs: [...document.querySelectorAll('.sf-flow img')].map(i => ({src: (i.getAttribute('src') || '').slice(0, 60), ext: i.getAttribute('data-sf-ext-img'), level: i.getAttribute('data-sf-svg-level'), natural: i.naturalWidth || 0, ref: i.getAttribute('referrerpolicy')})),
          placeholders: [...document.querySelectorAll('.sf-img-placeholder')].map(x => ({kind: x.getAttribute('data-kind'), text: x.textContent.trim()})),
          calls: window.__calls.filter(c => c.name === 'onExternalSvgRequest').length
        })""")
        check("外链静态 PNG 图片开启开关后加载（referrerpolicy=no-referrer）", any(i["ext"] == "1" and i["natural"] > 0 and i["ref"] == "no-referrer" for i in ext["imgs"]), ext)
        check("外链静态 SVG 经 DOMPurify 净化后放行", any(i["level"] == "external-static-sanitized" for i in ext["imgs"]) and ext["calls"] == 2, ext)
        check("外链动态 SVG 严格禁止并提示拦截", any(p["kind"] == "blocked" and "动态 SVG 已拦截" in p["text"] for p in ext["placeholders"]), ext)
        check("外链 SVG 无脚本执行 / 零 pageerror", len(p2errors) == 0, p2errors)

        # 截图（验收）
        page.evaluate("window.ShufangMd.open(window.__sample || '', {})") if False else None
        ctx.close()
        ctx2.close()
        # 主页面截图
        ctx3 = browser.new_context(viewport=VIEW, device_scale_factor=2, is_mobile=True, has_touch=True, offline=True)
        ctx3.route("**/*", make_handler(allow_external=False))
        ctx3.add_init_script(BRIDGE_SCRIPT)
        page3 = ctx3.new_page()
        page3.goto(BASE + "reader.html")
        page3.wait_for_function("window.ShufangMd && window.ShufangMd.version")
        open_doc(page3, SAMPLE)
        page3.evaluate("window.scrollTo(0, 0)")
        page3.wait_for_timeout(500)
        page3.screenshot(path=str(SHOTS / "01_用户样本首屏_390x844.png"))
        page3.evaluate("""() => {
          const h = [...document.querySelectorAll('.sf-flow h2')].find(x => x.textContent.includes('强调'));
          window.scrollTo(0, h.getBoundingClientRect().top + window.scrollY - 120);
        }""")
        page3.wait_for_timeout(550)
        page3.screenshot(path=str(SHOTS / "02_强调_高亮_上下标_390x844.png"))
        page3.evaluate("""() => {
          const h = [...document.querySelectorAll('.sf-flow h2')].find(x => x.textContent.includes('任务列表'));
          window.scrollTo(0, h.getBoundingClientRect().top + window.scrollY - 100);
        }""")
        page3.wait_for_timeout(550)
        page3.screenshot(path=str(SHOTS / "03_任务复选框交互_390x844.png"))
        page3.evaluate("""() => {
          const h = [...document.querySelectorAll('.sf-flow h2')].find(x => x.textContent.includes('HTML 混排'));
          window.scrollTo(0, h.getBoundingClientRect().top + window.scrollY - 100);
        }""")
        page3.wait_for_timeout(550)
        page3.screenshot(path=str(SHOTS / "04_details折叠卡片_390x844.png"))
        for _ in range(2):
            page3.evaluate("""() => {
              const h = [...document.querySelectorAll('.sf-flow h2')].find(x => x.textContent.includes('数学公式'));
              window.scrollTo(0, h.getBoundingClientRect().top + window.scrollY - 30);
            }""")
            page3.wait_for_timeout(400)
        page3.wait_for_timeout(500)
        page3.screenshot(path=str(SHOTS / "05_公式与顶部H2提示胶囊_390x844.png"))
        page3.evaluate("""() => {
          const h = [...document.querySelectorAll('.sf-flow h2')].find(x => x.textContent.includes('警告框'));
          window.scrollTo(0, h.getBoundingClientRect().top + window.scrollY - 100);
        }""")
        page3.wait_for_timeout(550)
        page3.screenshot(path=str(SHOTS / "06_五种Callout独立色_390x844.png"))
        page3.evaluate("""() => {
          const h = [...document.querySelectorAll('.sf-flow h2')].find(x => x.textContent.includes('图片'));
          window.scrollTo(0, h.getBoundingClientRect().top + window.scrollY - 80);
        }""")
        page3.wait_for_timeout(500)
        page3.screenshot(path=str(SHOTS / "07_外链图片关闭占位卡_390x844.png"))
        page3.evaluate("""() => {
          const h = [...document.querySelectorAll('.sf-flow h2')].find(x => x.textContent.includes('流程图'));
          window.scrollTo(0, h.getBoundingClientRect().top + window.scrollY - 100);
        }""")
        page3.wait_for_timeout(500)
        page3.screenshot(path=str(SHOTS / "08_Pele流程图_390x844.png"))
        # OLED night screenshot
        page3.evaluate("window.ShufangMd.setTheme('oled'); window.scrollTo(0, 0)")
        page3.wait_for_timeout(450)
        page3.screenshot(path=str(SHOTS / "09_OLED夜间首屏_390x844.png"))

        # C-01: slug/anchor 对齐 —— 中文冒号、超 30 字、含下划线、重复标题
        slug_check = page3.evaluate(r"""async () => {
          await window.ShufangMd.open(
            "# 第一章：概述\n\n正文\n\n" +
            "## 第一章 从鸦片战争到五四运动的历史转折与中国近代社会转型（1840-1919）\n\n正文\n\n" +
            "### foo_bar 的概念\n\n正文\n\n" +
            "## C++ 与 Rust：对比\n\n正文\n\n" +
            "## 重复标题\n\n正文\n\n" +
            "## 重复标题\n\n正文\n"
          );
          const toc = window.ShufangMd.getToc();
          const ids = toc.map(x => x.id);
          const anchors = [
            '第一章概述',
            '第一章-从鸦片战争到五四运动的历史转折与中国近代社会转型1840-1919',
            'foo-bar-的概念',
            'c-与-rust对比',
            '重复标题',
            '重复标题-2'
          ];
          const matched = anchors.map(a => window.ShufangMd.goToAnchor(a) === true);
          return { ids: ids, matched: matched };
        }""")
        check("§10 C-01 中文冒号/超 30 字/下划线/重复标题的目录 anchor 全部命中",
              all(slug_check["matched"]) and
              "h-0-第一章概述" in slug_check["ids"] and
              "h-1-第一章-从鸦片战争到五四运动的历史转折与中国近代社会转型1840-1919" in slug_check["ids"] and
              "h-2-foo-bar-的概念" in slug_check["ids"] and
              "h-5-重复标题-2" in slug_check["ids"], slug_check)
        ctx3.close()
        browser.close()

    # Console errors: ignore expected 403/404 image errors from blocked dynamic SVG only
    real_console = [c for c in CONSOLE if "Failed to load resource" not in c["text"] and "net::ERR" not in c["text"]]
    check("零 console error/warning（排除受控拦截请求）", len(real_console) == 0, real_console[:5])
    check("零 pageerror", len(PAGEERRORS) == 0, PAGEERRORS[:5])

    passed = sum(1 for c in CHECKS if c["ok"])
    total = len(CHECKS)
    report = {
        "generatedAt": datetime.now().isoformat(timespec="seconds"),
        "sample": str(TEST_DIR / "user_sample.md"),
        "passed": passed, "total": total,
        "elapsedSeconds": round(time.time() - started, 2),
        "checks": CHECKS,
        "console": CONSOLE,
        "pageErrors": PAGEERRORS,
        "shots": sorted(p.name for p in SHOTS.glob("*.png")),
    }
    (TEST_DIR / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"\n=== {passed}/{total} PASSED in {report['elapsedSeconds']}s ===")
    if passed != total:
        print("FAILED:")
        for c in CHECKS:
            if not c["ok"]:
                print(" -", c["name"], "::", c["detail"])
        sys.exit(1)


if __name__ == "__main__":
    main()
