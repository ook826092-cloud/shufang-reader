#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成随身书房内置原创纯中文教程书《随身书房使用指南》EPUB 3。

输出：app/src/main/assets/bundled_books/shufang_guide.epub
同时生成纯白简洁封面：OEBPS/images/cover.jpg（使用仓库自带霞鹜文楷字体渲染）。

脚本只用 Python 标准库 + Pillow，确定性输出（固定 UUID / 修改时间），可重复执行。
"""
from __future__ import annotations

import os
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
ASSET_OUT = ROOT / "app/src/main/assets/bundled_books/shufang_guide.epub"
COVER_FONT = ROOT / "app/src/main/res/font/lxgw_wenkai.ttf"
BUILD_DIR = ROOT / "build/bundled_books_guide"

BOOK_ID = "urn:uuid:7b3f0e5c-2d61-4a8e-9c34-5d8f1a6b2e70"
BOOK_TITLE = "随身书房使用指南"
BOOK_AUTHOR = "随身书房"
BOOK_DATE = "2026-12-22"
BOOK_MODIFIED = "2026-12-22T03:00:00Z"
BOOK_DESCRIPTION = (
    "《随身书房使用指南》：随身书房官方原创使用教程，纯简体中文。共九章，依次讲解界面认识、导入书籍、"
    "整理书架、阅读与翻页、高亮划线与笔记、Markdown 笔记编辑、页面总览与主题调色、WebDAV 同步与备份恢复、"
    "双日志诊断中心，并附快速索引与常见问题。"
)


def cover_image(dest: Path) -> None:
    """纯白底、黑字、极简的苹果风封面（零米黄、零脏阴影）。"""
    w, h = 1200, 1600
    img = Image.new("RGB", (w, h), "#FFFFFF")
    d = ImageDraw.Draw(img)

    # 左侧极浅冷灰书脊条与一道苹果蓝细线
    d.rectangle([0, 0, 46, h], fill="#F2F2F7")
    d.rectangle([46, 0, 50, h], fill="#007AFF")

    left = 150

    def font(size: int) -> ImageFont.FreeTypeFont:
        return ImageFont.truetype(str(COVER_FONT), size)

    # 顶部小字
    d.text((left, 180), "随 身 书 房", font=font(52), fill="#6B6B70")

    # 主标题
    d.text((left - 6, 470), "随身书房", font=font(196), fill="#000000", stroke_width=2, stroke_fill="#000000")
    d.text((left - 6, 720), "使用指南", font=font(196), fill="#000000", stroke_width=2, stroke_fill="#000000")

    # 分隔短线
    d.rectangle([left, 1010, left + 260, 1015], fill="#000000")

    # 副标题
    d.text((left, 1090), "从第一本书，到整间书房", font=font(56), fill="#1C1C1E")
    d.text(
        (left, 1190),
        "导入 · 整理 · 阅读 · 标注 · 笔记 · 同步 · 备份",
        font=font(40),
        fill="#6B6B70",
    )

    # 底部版本信息
    d.text((left, 1420), "二〇二六年十二月 · 第一版", font=font(38), fill="#6B6B70")

    dest.parent.mkdir(parents=True, exist_ok=True)
    img.save(dest, "JPEG", quality=92, optimize=True)


CSS = """@charset "UTF-8";
@namespace epub "http://www.idpf.org/2007/ops";
:root { color-scheme: light dark; }
html { font-size: 100%; }
body {
  margin: 0 auto;
  padding: 1.2em 1.1em 2.2em;
  max-width: 40em;
  font-family: "Noto Serif CJK SC", "Source Han Serif SC", "Songti SC", serif;
  line-height: 1.75;
  color: #1c1c1e;
  background: #ffffff;
  -webkit-text-size-adjust: 100%;
}
p { margin: 0 0 0.7em; text-indent: 2em; text-align: justify; }
h1 {
  margin: 0.4em 0 1.1em;
  font-family: "Noto Sans CJK SC", "PingFang SC", "Heiti SC", sans-serif;
  font-size: 1.6em;
  font-weight: 700;
  line-height: 1.35;
  letter-spacing: 0;
  text-indent: 0;
  border-bottom: 1px solid #e5e5ea;
  padding-bottom: 0.45em;
}
h2 {
  margin: 1.5em 0 0.55em;
  font-family: "Noto Sans CJK SC", "PingFang SC", "Heiti SC", sans-serif;
  font-size: 1.16em;
  font-weight: 700;
  line-height: 1.4;
  letter-spacing: 0;
  text-indent: 0;
}
h3 {
  margin: 1.1em 0 0.4em;
  font-family: "Noto Sans CJK SC", "PingFang SC", "Heiti SC", sans-serif;
  font-size: 1.02em;
  font-weight: 600;
  text-indent: 0;
}
ul, ol { margin: 0.5em 0 0.9em; padding-left: 1.6em; }
li { margin: 0.28em 0; text-align: justify; }
li p { text-indent: 0; margin: 0.3em 0; }
blockquote {
  margin: 0.9em 0;
  padding: 0.55em 0.9em;
  border-left: 3px solid #007aff;
  background: #f2f2f7;
  border-radius: 0 6px 6px 0;
}
blockquote p { text-indent: 0; margin: 0; }
.tip {
  margin: 0.9em 0;
  padding: 0.6em 0.9em;
  border: 1px solid #e5e5ea;
  border-left: 3px solid #007aff;
  background: #f7f7fa;
  border-radius: 0 6px 6px 0;
  font-size: 0.94em;
}
.tip p { text-indent: 0; margin: 0.25em 0; }
.tip .tip-title { font-weight: 700; }
code, .path {
  font-family: "Noto Sans Mono CJK SC", "Roboto Mono", monospace;
  font-size: 0.92em;
  background: #f2f2f7;
  padding: 0.08em 0.32em;
  border-radius: 4px;
}
.path { font-family: inherit; }
table { width: 100%; border-collapse: collapse; margin: 0.9em 0; font-size: 0.95em; }
th, td { border: 1px solid #e5e5ea; padding: 0.42em 0.55em; text-align: left; vertical-align: top; }
th { background: #f2f2f7; font-weight: 700; }
td p, th p { text-indent: 0; margin: 0; }
a { color: #007aff; text-decoration: none; }
a.noteref { font-size: 0.75em; vertical-align: super; line-height: 0; padding: 0 0.1em; }
aside[epub|type~="footnote"] { margin-top: 1.6em; padding-top: 0.7em; border-top: 1px solid #e5e5ea; font-size: 0.92em; }
aside[epub|type~="footnote"] p { text-indent: 0; }
.visually-hidden {
  position: absolute;
  width: 1px; height: 1px;
  margin: -1px; padding: 0; border: 0;
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
}
.cover-page { margin: 0; padding: 0; text-align: center; }
.cover-page img { display: block; width: 100%; max-width: 100%; height: auto; margin: 0 auto; }
.titlepage { margin-top: 18%; text-align: center; }
.titlepage h1.book-title {
  margin: 0;
  padding: 0;
  border-bottom: 0;
  font-family: inherit;
  font-size: 2em;
  font-weight: 700;
  line-height: 1.4;
  text-indent: 0;
  letter-spacing: 0;
}
.titlepage .book-author { margin-top: 1.2em; font-size: 1.05em; text-indent: 0; color: #6b6b70; }
.titlepage .book-note { margin-top: 2.4em; font-size: 0.92em; text-indent: 0; color: #6b6b70; }
.toc-nav .toc { list-style: none; padding-left: 0; }
.toc-nav .toc li { margin: 0.55em 0; }
.landmark-list { list-style: none; padding-left: 0; }
.colophon p { text-indent: 0; }
.small { font-size: 0.9em; color: #6b6b70; }
@media (prefers-color-scheme: dark) {
  body { color: #f2f2f7; background: #000000; }
  h1 { border-bottom-color: #38383a; }
  blockquote { background: #1c1c1e; border-left-color: #0a84ff; }
  .tip { background: #1c1c1e; border-color: #38383a; border-left-color: #0a84ff; }
  code, .path { background: #1c1c1e; }
  th { background: #1c1c1e; }
  th, td { border-color: #38383a; }
  .titlepage .book-author, .titlepage .book-note, .small { color: #98989e; }
  a { color: #0a84ff; }
  a.noteref { color: #0a84ff; }
}
"""


CHAPTERS = [
    {
        "id": "preface",
        "file": "text/preface.xhtml",
        "nav": "写在前面",
        "title": "写在前面",
        "body": """
<p>这本小书介绍「随身书房」的日常用法。随身书房是一款本地优先的安卓阅读器：零账号、零广告、不追踪，所有书籍、阅读进度、书签、笔记与设置都保存在你自己的设备上。</p>
<p>全书按第一次使用的顺序编排：先把书导入书架，再整理书架，然后阅读、翻页、做标注，接着学习用 Markdown 记笔记、使用页面总览与主题调色，最后是 WebDAV 同步、备份恢复与双日志诊断中心。每一章都只讲真实存在的入口与按钮名称，照着点就能找到。</p>
<p>首次安装后，书架里已经放好两本书：一本是中篇样书《许明远》，可以直接打开体验目录、脚注、高亮与排版；另一本就是这本《随身书房使用指南》。两本书都随应用内置、离线可读，只在首次安装时自动加入书架，删除后不会反复出现。</p>
<div class="tip"><p class="tip-title">怎么读这本指南</p><p>不必从头背到尾。遇到哪个功能，翻到对应章节看两三分钟，再回到书里试一遍，最快上手。书末的「快速索引」把常用设置路径汇总成一张表，方便随时查阅。</p></div>
""",
    },
    {
        "id": "ch01",
        "file": "text/ch01.xhtml",
        "nav": "第一章　认识随身书房",
        "title": "第一章　认识随身书房",
        "body": """
<p>打开随身书房，最下方是一条悬浮在底部的导航栏，共有四个标签：主页、书架、网页收藏、统计。导航栏右侧还有一个独立的圆形放大镜按钮，用来搜索书库和网络。</p>
<h2>主页：继续读下去</h2>
<p>主页顶部左侧是你的头像，轻点头像进入设置。主页中间最醒目的卡片是「继续阅读」，显示你最近在读的那本书，点一下就能接着读；下面是「最近读过」的横排小书封。</p>
<p>再往下是「阅读目标」卡片，记录今天的阅读时长、每日目标和连续阅读天数，点卡片可以修改每日目标。在主页顶部轻轻下拉再松手，可以直接回到最近在读的那本书。</p>
<h2>书架：两列大书封</h2>
<p>书架默认使用「标准网格」布局：一排两本大书封，并且采用无字模式——有真实封面的书只展示封面、底部的进度微字和「…」，不会把书名重复压在封面上；没有封面的书会把书名排在素净的默认封面里。想看完整的书名与作者，可以切换到「列表」布局。</p>
<h2>网页收藏与统计</h2>
<p>「网页收藏」标签用来保存网页文章卡片，配合内置浏览器，可以把网页存为离线文章稍后再读。「统计」标签汇总阅读时长、连续天数、每周阅读数据、常用标签以及批注与书签。</p>
<h2>设置在哪里</h2>
<p>主页左上角头像就是设置入口。设置页从上到下分为几个分组：工具与书库、阅读与外观、数据与隐私、连接与服务、系统与关于；顶部还有搜索栏，记不住某个选项在哪时，直接搜名称即可。</p>
""",
    },
    {
        "id": "ch02",
        "file": "text/ch02.xhtml",
        "nav": "第二章　导入书籍",
        "title": "第二章　导入书籍",
        "body": """
<p>把书放进书架只有一个入口：书库右上角的「+」。点开后是「导入」面板，最上面一组是「Markdown 文档」，下面依次是五种导入方式：选择文件、授权一个书籍文件夹、选择文件夹书籍、WebDAV、OPDS。</p>
<h2>从手机里选文件</h2>
<p>点「选择文件」，系统文件选择器会打开，你可以一次多选几本书。随身书房支持 EPUB、PDF、TXT、MOBI、AZW、AZW3、CBZ、Markdown、DOCX、DOC 等常见格式，不支持带版权保护<sup><a class="noteref" id="fn-drm-ref" epub:type="noteref" role="doc-noteref" href="#fn-drm">1</a></sup>的书籍文件。</p>
<p>选好后进入导入确认页，勾选要导入的书，再点「确认并导入」。如果当前正在某个分类文件夹里，还可以选择导入到当前文件夹，或者导入到书库根目录。</p>
<h2>授权一个书籍文件夹</h2>
<p>如果你的书很多，或者习惯用文件夹管理书籍，可以先点「授权一个书籍文件夹」，用系统界面授权一个目录。授权一次以后，应用会记住它：之后点「选择文件夹书籍」，就能像逛文件夹一样逐层浏览这个目录里的书，支持按名称、大小、时间、格式排序，也支持搜索文件名。</p>
<p>在文件夹书籍页可以多选批量导入；导入时如果开启「按授权文件夹归类」，应用会按原来的目录结构自动建立分类。若你已授权书籍文件夹，再次从外部打开文件时，系统会询问是「复制到应用内文件夹」，还是移动到授权文件夹里。</p>
<h2>远程书库与重复检测</h2>
<p>「WebDAV」和「OPDS」用来连接远程书库，浏览网盘或书库服务器里的书并下载导入。无论用哪种方式导入，应用都会检查重复：来源相同或内容相同的书不会重复入库，而是直接打开书架上已有的那一本。</p>
<div class="tip"><p class="tip-title">小提示</p><p>选择文件导入默认会复制到应用内文件夹，原文件留在原位置不动；离线时也能正常阅读。</p></div>
<aside epub:type="footnote" role="doc-footnote" id="fn-drm"><p><a class="noteref" role="doc-backlink" href="#fn-drm-ref">1</a>　版权保护（DRM）指对电子书内容加密或绑定特定阅读器的技术。随身书房不处理受保护的书籍文件，只支持你能自由读取的文件。</p></aside>
""",
        "footnoteRef": ("fn-drm", "fn-drm-ref", "版权保护"),
    },
    {
        "id": "ch03",
        "file": "text/ch03.xhtml",
        "nav": "第三章　整理书架",
        "title": "第三章　整理书架",
        "body": """
<p>书多了以后，整理比阅读更重要。书架右上角的「…」菜单集中了所有整理工具：排序方式、书架布局、分类与标签，以及 WebDAV 同步状态。</p>
<h2>排序与布局</h2>
<p>「排序方式」提供最近阅读、加入时间、书名首字母、作者首字母和自定义五种选择。「书架布局」提供标准网格、紧凑网格和列表三种：标准网格是一排两本的无字大书封，紧凑网格能看到更多封面，列表则显示完整书名、作者与进度。</p>
<h2>文件夹、分类与标签</h2>
<p>在「…」菜单里进入「分类与标签」，可以新建分类文件夹，也可以管理自己的标签。新建文件夹时，「文件夹位置」可选「仅书架分类」或绑定一个已授权的目录：前者只改变书架里的归类，不会在存储中创建真实文件夹；后者会在授权目录中创建真实文件夹，并与书架保持同步。</p>
<p>文件夹支持多级子文件夹，可以重命名、移动、设置文件夹封面，也可以删除。删除文件夹不会删掉书，里面的书会移回书库根目录。「我的标签」适合跨文件夹给书打标记，一本书可以同时属于多个标签。</p>
<h2>长按一本书</h2>
<p>长按书封（或点书封上的「…」）会打开这本书的操作菜单，常用的都在这里：书本详情、标记已读、加入待读、收藏、置顶、添加标签、移入文件夹、书签高亮与笔记、导出书籍、自定义封面、隐藏、归档和删除。</p>
<ul>
<li><strong>书本详情</strong>：查看作者、简介、总字数、预计读完时间、阅读进度、已读时长、格式与文件大小，也可以编辑元数据或导出笔记。</li>
<li><strong>自定义封面</strong>：可以从本地相册选图、用网络搜索找封面，或者裁切选取封面区域。</li>
<li><strong>加入待读</strong>：书中途不想读时，先放进待读清单；主页顶部的待读入口可以集中查看。</li>
<li><strong>隐藏</strong>：把书移进隐藏书库。隐藏前需要先设置 6 位数字密码；在书库顶部下拉，输入密码后即可查看隐藏的书。</li>
<li><strong>归档</strong>：归档的书不再显示在书架里，阅读统计和笔记始终保留，随时可以恢复。归档的书可以在「设置 › 隐私 › 已归档的图书」里找回。</li>
</ul>
<h2>多选批量操作</h2>
<p>进入书架的多选模式（顶栏的铅笔按钮，或「…」菜单里的编辑/多选入口），就能勾选多本书一起处理：批量删除、打标签、隐藏、移动、修复元数据或导出；右上角可以一键全选或取消全选。</p>
""",
    },
    {
        "id": "ch04",
        "file": "text/ch04.xhtml",
        "nav": "第四章　阅读与翻页",
        "title": "第四章　阅读与翻页",
        "body": """
<p>在主页点「继续阅读」，或者在书架轻点书封，一次点击就能直接打开阅读页。阅读时界面默认隐藏，让整屏都留给文字；轻点页面中间，菜单就会出现，再点一下空白处或再次轻点中间即可收起。</p>
<h2>阅读界面上的按钮</h2>
<p>菜单出现后，左上角是返回；右上角是书签按钮，点亮就为当前页添加书签，再点一次取消。底部有一条极细的进度条，下面一排是：章节胶囊、主题、听书和更多。</p>
<ul>
<li><strong>章节胶囊</strong>：显示当前章节名，点开是「目录」与「书签」两个分页。目录里可以展开或折叠分卷，一键翻到最顶或最底，也可以「返回当前章节」。</li>
<li><strong>主题</strong>：打开「主题与设置」面板，详见第七章。</li>
<li><strong>听书</strong>：开始语音朗读，详见本章后半部分。</li>
<li><strong>更多</strong>：收纳目录、页面总览、笔记、搜索、复制 AI 上下文块、高亮规则、替换规则、逐行导读、自动阅读、仿生阅读等功能。</li>
</ul>
<h2>翻页与排版</h2>
<p>左右轻点页面两侧或左右滑动即可翻页；上下滚动模式则直接滑动阅读。翻页动画、速度与点击区域等都能在「主题」面板的「操作」分页里调整。</p>
<p>翻页动画有仿真、滑动、上下、渐变、扫过几种，还可以开启「电子墨水屏模式」：固定浅色纸面与深色文字，关闭动效与模糊，翻页可选即时切换、扫过或渐变。</p>
<p>EPUB 与 MOBI 书支持两种排版：「书籍原排版」保留出版社的版式与配色；「阅读器排版」使用你统一的字体、段距和页边距，加载更快，也更适合长时间阅读。在「主题」面板里可以随时切换。</p>
<p>文字类设置都在「主题」面板里：字体、字号、行距、字距、段距、首行缩进、对齐方式、左右与上下边距、简繁转换，以及横排或竖排的排版方向。背景可以选择冷白、浅灰、OLED 纯黑，也可以自定义文字颜色与亮度。阅读页的四个角还能分别显示时间、电量、章节或页码等信息，入口同样在「主题」面板的「操作」分页。</p>
<h2>书内搜索与不同格式</h2>
<p>「更多」里的「搜索」可以在整本书里查找关键词，点结果直接跳到对应位置。打开 TXT 书时，「更多」还会多出三项：编辑、切换编码和 TXT 目录规则。目录规则可以「自动选择」，也可以按标题外观选内置规则，或者写自定义正则与标题模板；遇到第三方阅读软件的规则文件，也能在确认后导入为兼容规则。</p>
<p>PDF 分两种情况：扫描版或图片版直接以原版页面阅读；带文字层的 PDF 可以用「将 PDF 解析为电子书」在本机后台重新排版，原 PDF 文件不受影响。漫画 CBZ 包支持双页对开等阅读方向设置。</p>
<h2>听书</h2>
<p>点「听书」可以选择系统默认语音引擎，也可以使用第三方语音服务（例如 OpenAI TTS 或小米 MiMo，需要你在「设置 › 连接与服务 › 服务 › 第三方 TTS 服务」里自行配置，接口密钥只加密保存在本机）。朗读时可调语速和音调，设置定时关闭、朗读时自动翻页，或从当前页开始听；朗读过程中还可以随时回到你刚才读的那一页。悬浮窗字幕可在听书设置里开启，开启后在其他应用上方也能看到当前朗读的短句。</p>
""",
    },
    {
        "id": "ch05",
        "file": "text/ch05.xhtml",
        "nav": "第五章　高亮、划线与笔记",
        "title": "第五章　高亮、划线与笔记",
        "body": """
<p>遇到想留下的句子，直接长按文字。选中的文字两端会出现手柄，拖动调整范围；也可以单击目标结尾完成选择；把选区拖到页面角落还能翻页继续选。</p>
<h2>浮动菜单</h2>
<p>松开手指后，选区旁会弹出浮动菜单，常用项有：高亮、划线、笔记、复制、字典、替换、搜索、网络搜索。点「高亮」或「划线」立即生效；点「笔记」可以写下自己的想法。浮动菜单里的项目与顺序，可以在「浮动菜单设置」里按自己的习惯调整。</p>
<h2>颜色、线型与阅读标记标签</h2>
<p>高亮与划线的颜色来自可配置的高亮色卡。在设置里可以管理「高亮颜色色卡」：创建新色卡、给色卡命名、逐项设置颜色，或者恢复默认。色卡修改后，浮动菜单和已有标注都会跟着使用新颜色。</p>
<p>「阅读标记标签」用来给标注归类。标签是全局的，可以改名、删除，并设置颜色与线型；改名或删除会立即应用到所有书籍的阅读标记，但不会影响给书打的书籍标签。</p>
<h2>查看与导出笔记</h2>
<p>在阅读器点「更多 › 笔记」，可以看到本书的书签、高亮和笔记三个分页。在书架长按一本书，选择「书签高亮与笔记」同样可以进入；书本详情页的「笔记与高亮」也能查看并导出。导出的内容包含书名、所在章节、高亮内容、笔记原文与你写的笔记。</p>
<h2>高亮规则</h2>
<p>如果你经常想标出某一类词句，「更多」菜单里的「高亮规则」可以帮上忙：用正则表达式写出规则，指定文字颜色、字体、下划线样式、粗体或斜体，符合条件的文字会在整本书里自动高亮。打开「归纳到笔记」后，应用会扫描整本书并生成一份可以导出的规则笔记。</p>
<div class="tip"><p class="tip-title">小提示</p><p>「统计」标签里的「批注与书签」汇总了所有书的高亮和笔记；每本书的详情页也能看到这本书专属的批注与书签数量。</p></div>
""",
    },
    {
        "id": "ch06",
        "file": "text/ch06.xhtml",
        "nav": "第六章　用 Markdown 记笔记",
        "title": "第六章　用 Markdown 记笔记",
        "body": """
<p>随身书房内置了一个纯本地的 Markdown 编辑器，既可以随手新建一篇笔记，也可以打开手机里的 .md 文件继续写。</p>
<h2>在哪里新建和打开</h2>
<p>点书库右上角的「+」打开「导入」面板，最上面一组就是「Markdown 文档」：选「新建 Markdown 文档」直接开始写；选「打开并编辑 .md 文件」从手机里挑选已有文稿。已经在书架里的 Markdown 书，打开后点右上角的「编辑 Markdown」就能回到编辑器，长按书封也能看到这个入口。</p>
<h2>编辑与预览</h2>
<p>编辑器顶部常驻「编辑 / 预览」切换。在「编辑」状态，下方工具栏提供标题、加粗、斜体、行内代码、引用、无序列表、任务清单、链接、撤销和重做；底部实时显示字数和行数，以及「已保存 / 未保存 / 草稿已自动保存」状态。</p>
<p>切到「预览」后文稿完全只读锁定：点击正文不会弹出键盘，必须手动点回「编辑」才能改字。预览支持标题、列表、表格、任务清单、代码高亮、脚注、数学公式、流程图与提示框；如果文稿里有外部链接，预览状态会拦截并给出提示。</p>
<h2>保存、草稿与导出</h2>
<p>编辑器右上角的「更多操作」菜单里有：新建文稿、打开 .md 文件、另存为 / 导出 .md。关闭文稿时如果有未保存的修改，应用会询问是否保存；如果上次编辑的草稿没有保存，下次打开可以恢复或丢弃。</p>
<p>保存文稿后，它会自动加入书架，之后在书架上就能像普通书一样打开阅读。如果你打开的是外部 .md 文件，而原文件后来发生了变化，应用会提示你选择「更新阅读内容」或「继续使用当前版本」；无法重新定位的笔记会保留，并标记为「原文已变化」。</p>
<h2>Markdown 书的阅读体验</h2>
<p>Markdown 书以纯上下连续滚动的方式阅读，长文会分块渲染，不会一次加载全部内容。外链会交给内置浏览器打开，阅读过程中不会跳出应用。</p>
""",
    },
    {
        "id": "ch07",
        "file": "text/ch07.xhtml",
        "nav": "第七章　页面总览与主题调色",
        "title": "第七章　页面总览与主题调色",
        "body": """
<h2>页面总览：缩略图页墙</h2>
<p>想回头看前面某一页，不必一页页翻。在阅读器底部点「更多 › 页面总览」，就会打开两列排布的真实页面缩略图墙：当前页用蓝色细框标出，轻点任意一页直接跳回那一页。</p>
<p>翻过的页面会自动保存在本机的缩略图缓存里。如果当前还没有可用缩略图，页面会提示「还没有页面缩略图」，翻过的页面会自动出现在这里。</p>
<h2>自定义主题调色器</h2>
<p>想自己调一套最舒服的阅读配色，打开「设置 › 阅读与外观 › 显示与外观」，在「应用外观」一栏里找到「自定义主题调色器」。</p>
<ul>
<li><strong>实时预览</strong>：页面顶部是一张真实排版的预览书页，背景、正文、强调色和进度都按当前配色实时显示。</li>
<li><strong>颜色</strong>：可以分别调整背景、正文、强调三个颜色通道，每个通道用色相、饱和度、明度三个滑块微调。</li>
<li><strong>预设</strong>：「底纸预设」提供纯白纸面、冷灰白、OLED 纯黑和深灰；「Apple 经典色彩」一栏还有红、橙、黄、绿、蓝、紫等常用色。</li>
<li><strong>对比度提示</strong>：调色器会实时计算正文与背景的对比度，并标出「对比度优秀 · WCAG AAA」「对比度良好 · WCAG AA」等等级；建议正文对比度不低于 4.5:1，长时间阅读更护眼。</li>
<li><strong>保存与应用</strong>：给主题起个名字后点「保存」，会出现在「我的主题」里；点选某个主题可以「应用」，也可以删除。所有自定义主题只保存在本机，不上传、不联网。</li>
</ul>
<h2>主题套装与阅读外观</h2>
<p>阅读器的「主题」面板里还有「主题套装」：默认、夜间、羊皮纸、护眼，以及跟随书籍配色的「原排版」。可以新增主题套装、点击编辑、长按拖动排序、设为当前，也可以勾选「只应用到本书」；整套主题还能导出为文件或从文件导入。</p>
<p>阅读外观本身也完全可调：字体支持系统字体与导入自定义 .ttf / .otf 字体，默认的霞鹜文楷可以按需下载；字号、行距、字距、段距、缩进、对齐、边距、背景、文字颜色和亮度都在「主题」面板内。深色模式与主题色则在「设置 › 阅读与外观 › 显示与外观」里调整。</p>
""",
    },
    {
        "id": "ch08",
        "file": "text/ch08.xhtml",
        "nav": "第八章　WebDAV 同步与备份恢复",
        "title": "第八章　WebDAV 同步与备份恢复",
        "body": """
<p>随身书房默认只把数据保存在本机。如果你有多台设备，或者想给书库留一份远程副本，可以使用 WebDAV<sup><a class="noteref" id="fn-webdav-ref" epub:type="noteref" role="doc-noteref" href="#fn-webdav">1</a></sup> 同步与本地备份。</p>
<h2>WebDAV 同步</h2>
<p>入口在「设置 › 连接与服务 › 服务 › 同步与远程书库 › WebDAV 同步」。首次使用点「配置」，依次填写：</p>
<ul>
<li><strong>服务器地址</strong>：建议填写完整的 WebDAV 访问地址，例如 Nextcloud 通常形如 https://主机/remote.php/dav/files/账号/。</li>
<li><strong>账号与密码</strong>：密码只加密保存在本机系统密钥库中，不会显示或泄露给其他方；留空表示继续使用已保存的密码。</li>
<li><strong>同步目录</strong>：可选，默认目录名为 Shufang。</li>
<li><strong>同步方式</strong>：自动或手动。</li>
</ul>
<p>填好后可以先「测试连接」，确认服务器可用后点「保存并启用」。以后在 WebDAV 同步页可以「立即同步」，也能看到上次同步时间和连接状态。</p>
<p>「同步内容」可以按需勾选：书本原文件、个人资料与设置、书架组织、阅读数据与统计，至少选择一项。数据只会传输到你自己配置的 WebDAV 服务器；连接家里的 NAS 或局域网服务器时，需要允许应用访问本地网络。应用还提供「清理重复的云端旧版本」工具，用来整理修改书籍内容前留下的同名旧副本。</p>
<p>如果遇到连接问题，应用会给出明确原因：例如 401 认证失败（若服务器开启两步验证，请使用应用专用密码）、403 拒绝访问、404 地址不存在、409 无法创建同步目录、503 服务暂时不可用、证书校验失败、连接超时等，照着提示检查对应一项即可。</p>
<h2>备份与恢复</h2>
<p>入口在「设置 › 数据与隐私 › 备份与恢复」。点「备份数据」前，可以选择备份内容：全部可读取的书籍原文件（包括通过系统文件选择器授权读取的书籍原文件）、书架布局、文件夹、标签与自定义封面、阅读进度、统计、书签、笔记与高亮、头像昵称与应用阅读设置、自定义字体与阅读背景。</p>
<p>密码、令牌、目录授权和设备状态不会写入备份，因此把备份交给别人也不会泄露这些凭据。</p>
<p>「恢复数据」会完整替换当前的书库、阅读数据、可迁移设置和自定义资源；密码、令牌、WebDAV 凭据、目录授权及设备标识会保留。恢复完成后，请按提示重启应用。</p>
<h2>定时本地备份</h2>
<p>在备份与恢复页还可以开启「定时本地备份」：选择一个本机文件夹，设置每天备份的时间和保留最近几份。新备份校验成功后，应用只清理这个文件夹里由本机自动生成的旧备份；手机进入省电状态时，备份时间可能略有延后。</p>
<aside epub:type="footnote" role="doc-footnote" id="fn-webdav"><p><a class="noteref" role="doc-backlink" href="#fn-webdav-ref">1</a>　WebDAV 是一种通用的网盘同步协议，Nextcloud、坚果云、群晖 NAS 等都可以作为 WebDAV 服务器使用。</p></aside>
""",
        "footnoteRef": ("fn-webdav", "fn-webdav-ref", "WebDAV 是一种通用的网盘同步协议"),
    },
    {
        "id": "ch09",
        "file": "text/ch09.xhtml",
        "nav": "第九章　双日志诊断中心",
        "title": "第九章　双日志诊断中心",
        "body": """
<p>遇到问题想反馈，或者就是想看看应用在后台做了什么，「双日志诊断中心」都能帮上忙。入口在「设置 › 系统与关于 › 双日志诊断中心」。</p>
<h2>两类日志与导出</h2>
<p>诊断中心收录两类日志：请求日志和应用报错。日志按保留策略自动管理，支持导出为 JSON、TXT 或 Markdown 报告，也可以直接分享。默认开启「分享/导出时自动脱敏」：网址中的参数令牌、敏感请求头、登录凭证、密钥、邮箱和网络地址会被脱敏。如果关闭这个开关，应用会先提醒你报告将包含原始敏感字段，请谨慎分享。</p>
<h2>生成诊断包</h2>
<p>需要复现并记录问题时，在「生成诊断包」页按两步走：</p>
<ol>
<li>先选择问题类型（导入或解析、打开书籍、排版或渲染、翻页、文本选择或标注、听书、同步、备份或转换、其他），填写你看到的现象，阅读说明后点「同意并开始」。</li>
<li>你可以退出页面去复现问题；复现完成后回来点「结束并生成诊断包」。如果问题偶发、无法稳定复现，可以直接「导出最近日志」。</li>
</ol>
<p>生成时还可以附加最多 3 张截图。诊断记录只保存在本机应用私有目录：书籍编号等标识会用随机盐做哈希，本地路径、链接、账号、令牌、密码等会被移除或脱敏，不会记录书籍正文、笔记正文、标注文本或数据库快照。诊断包只在你主动点「分享诊断包」或「保存到文件」时才会离开设备。</p>
<p>如果应用上次异常退出，下次打开诊断相关页面时会看到「发现上次异常退出的现场，可生成诊断包」，按上面两步生成即可附带清理后的错误堆栈。</p>
<h2>六维性能监测</h2>
<p>在日志中心总开关开启的前提下，双日志诊断中心还提供「性能监测总开关」（默认关闭，开启前零开销，不采集书名）。打开后会在本地异步记录六个维度的数据：</p>
<ul>
<li><strong>启动耗时</strong>：冷启动、温启动、热启动，以及首帧与首屏可交互耗时。</li>
<li><strong>开书与解析</strong>：不同书籍格式的打开耗时、是否冷启动渲染内核、解析耗时。</li>
<li><strong>渲染掉帧</strong>：单帧耗时的中位数与高分位、掉帧率和当前刷新率。</li>
<li><strong>内存与垃圾回收</strong>：托管内存与原生内存占用、可用内存和低内存预警。</li>
<li><strong>主线程卡顿与慢 I/O</strong>：主线程阻塞、慢 I/O 与慢帧次数和最近一次耗时。</li>
<li><strong>网络与发热</strong>：网络请求数量、首包平均耗时与设备发热状态。</li>
</ul>
<p>性能数据可以导出为 JSON 或 TXT 报告，也可以一键清空。</p>
""",
    },
    {
        "id": "appendix",
        "file": "text/appendix.xhtml",
        "nav": "附录　快速索引与常见问题",
        "title": "附录　快速索引与常见问题",
        "body": """
<h2>常用设置路径速查</h2>
<table>
<thead>
<tr><th scope="col">想做的事</th><th scope="col">入口路径</th></tr>
</thead>
<tbody>
<tr><td>导入书籍</td><td>书库右上角「+」</td></tr>
<tr><td>新建 Markdown 笔记</td><td>书库右上角「+」→ Markdown 文档 → 新建 Markdown 文档</td></tr>
<tr><td>切换排序与书架布局</td><td>书库右上角「…」</td></tr>
<tr><td>找回归档的书</td><td>设置 › 隐私 › 已归档的图书</td></tr>
<tr><td>查看隐藏书库</td><td>书库顶部下拉，输入 6 位数字密码</td></tr>
<tr><td>自定义主题调色器</td><td>设置 › 阅读与外观 › 显示与外观 › 自定义主题调色器</td></tr>
<tr><td>WebDAV 同步</td><td>设置 › 连接与服务 › 服务 › 同步与远程书库 › WebDAV 同步</td></tr>
<tr><td>备份与恢复</td><td>设置 › 数据与隐私 › 备份与恢复</td></tr>
<tr><td>双日志诊断中心</td><td>设置 › 系统与关于 › 双日志诊断中心</td></tr>
<tr><td>第三方 TTS 服务</td><td>设置 › 连接与服务 › 服务 › 第三方 TTS 服务</td></tr>
</tbody>
</table>
<h2>常见问题</h2>
<h3>书架里的《许明远》和这本指南从哪里来？</h3>
<p>它们是随身书房首次安装时自动加入的两本原创样书，随安装包内置，离线也能读。删除之后不会反复出现在书架上；如果以后想再读，需要重新安装应用。</p>
<h3>随身书房会把我的书或数据传到服务器吗？</h3>
<p>不会。随身书房没有自己的服务器，也没有账号体系、广告或统计上报。只有你主动配置了 WebDAV 同步或第三方语音服务时，对应内容才会发往你自己填写的那个地址。</p>
<h3>换了手机，怎么把书架搬过去？</h3>
<p>在旧设备上「备份数据」，把备份文件保存到安全的位置，再在新设备上「恢复数据」选择这份备份；或者两台设备都配置同一个 WebDAV 同步目录，同步完成后即可在新设备上看到书和阅读数据。</p>
<h3>为什么有些书打开后排版不一样？</h3>
<p>EPUB 与 MOBI 默认可能使用书籍自带的原排版。打开阅读器底部的「主题」面板，切换成「阅读器排版」，就能统一按你的字号、行距和边距显示。</p>
<h3>如何把某一本书的笔记拿出来？</h3>
<p>在书架长按这本书，选「书签高亮与笔记」或进入「书本详情」，点「导出笔记」，就能把书签、高亮和笔记导出成文本。</p>
""",
    },
    {
        "id": "colophon",
        "file": "text/colophon.xhtml",
        "nav": "版权页",
        "title": "版权页",
        "body": """
<p><strong>书名</strong>　随身书房使用指南</p>
<p><strong>编著</strong>　随身书房</p>
<p><strong>版本</strong>　第一版 · 二〇二六年十二月二十二日</p>
<p><strong>格式</strong>　EPUB 3.0 可重排数字版，简体中文横排</p>
<p><strong>说明</strong>　本书是随身书房应用内置的原创使用教程，随应用离线提供，纯简体中文，不含任何第三方版权内容，也不含任何上游预置样书或旧品牌内容。书中提到的功能名称与按钮名称，均以随身书房当前版本为准。</p>
<p>随身书房：本地优先、零账号、零广告的个人阅读器。把整间书房，装进口袋。</p>
""",
    },
]


def cover_xhtml() -> str:
    return """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" lang="zh-CN" xml:lang="zh-CN">
<head>
  <meta charset="utf-8"/>
  <title>封面 · 随身书房使用指南</title>
  <link rel="stylesheet" type="text/css" href="../styles/main.css"/>
</head>
<body class="cover-page">
<main class="cover-main">
<section id="cover" class="cover" epub:type="cover" role="region" aria-label="封面">
  <h1 class="visually-hidden">封面 · 随身书房使用指南</h1>
  <img src="../images/cover.jpg" alt="《随身书房使用指南》封面：纯白底色，黑色大字书名「随身书房 使用指南」，副标题「从第一本书，到整间书房」。"/>
</section>
</main>
</body>
</html>
"""


def titlepage_xhtml() -> str:
    return """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" lang="zh-CN" xml:lang="zh-CN">
<head>
  <meta charset="utf-8"/>
  <title>扉页 · 随身书房使用指南</title>
  <link rel="stylesheet" type="text/css" href="../styles/main.css"/>
</head>
<body epub:type="frontmatter">
<main>
  <section class="titlepage" epub:type="titlepage" aria-labelledby="book-title">
    <h1 class="book-title" id="book-title">随身书房使用指南</h1>
    <p class="book-author">随身书房　编著</p>
    <p class="book-note">从第一本书，到整间书房</p>
  </section>
</main>
</body>
</html>
"""


def chapter_xhtml(chapter: dict) -> str:
    body = chapter["body"].strip("\n")
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" lang="zh-CN" xml:lang="zh-CN">
<head>
  <meta charset="utf-8"/>
  <title>{chapter['title']} · 随身书房使用指南</title>
  <link rel="stylesheet" type="text/css" href="../styles/main.css"/>
</head>
<body epub:type="bodymatter">
<h1>{chapter['title']}</h1>
{body}
</body>
</html>
"""


def nav_xhtml() -> str:
    items = []
    for ch in CHAPTERS:
        href = ch["file"]
        items.append(f'<li><a href="{href}">{ch["nav"]}</a></li>')
    toc = "\n".join(items)
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" lang="zh-CN" xml:lang="zh-CN">
<head>
  <meta charset="utf-8"/>
  <title>目录 · 随身书房使用指南</title>
  <link rel="stylesheet" type="text/css" href="styles/main.css"/>
</head>
<body class="toc-page" epub:type="frontmatter">
<nav class="toc-nav" epub:type="toc" role="doc-toc" id="toc">
<h1 id="toc-title">目录</h1>
<ol class="toc">
{toc}
</ol>
</nav>
<nav class="landmarks" epub:type="landmarks" role="navigation" id="landmarks">
<h2>导航地标</h2>
<ol class="landmark-list">
<li><a epub:type="cover" href="text/cover.xhtml">封面</a></li>
<li><a epub:type="toc" href="nav.xhtml#toc">目录</a></li>
<li><a epub:type="bodymatter" href="text/preface.xhtml">正文</a></li>
<li><a epub:type="colophon" href="text/colophon.xhtml">版权页</a></li>
</ol>
</nav>
</body>
</html>
"""


def ncx_xml() -> str:
    points = []
    for index, ch in enumerate(CHAPTERS, start=1):
        points.append(
            f"""    <navPoint id="np-{index}" playOrder="{index}">
      <navLabel><text>{ch['nav']}</text></navLabel>
      <content src="{ch['file']}"/>
    </navPoint>"""
        )
    nav_map = "\n".join(points)
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1" xml:lang="zh-CN">
  <head>
    <meta name="dtb:uid" content="{BOOK_ID}"/>
    <meta name="dtb:depth" content="1"/>
    <meta name="dtb:totalPageCount" content="0"/>
    <meta name="dtb:maxPageNumber" content="0"/>
  </head>
  <docTitle><text>{BOOK_TITLE}</text></docTitle>
  <docAuthor><text>{BOOK_AUTHOR}</text></docAuthor>
  <navMap>
{nav_map}
  </navMap>
</ncx>
"""


def opf_xml() -> str:
    manifest = [
        '<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>',
        '<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>',
        '<item id="css" href="styles/main.css" media-type="text/css"/>',
        '<item id="cover-image" href="images/cover.jpg" media-type="image/jpeg" properties="cover-image"/>',
        '<item id="cover-page" href="text/cover.xhtml" media-type="application/xhtml+xml"/>',
        '<item id="titlepage" href="text/titlepage.xhtml" media-type="application/xhtml+xml"/>',
    ]
    spine = ['<itemref idref="cover-page"/>', '<itemref idref="titlepage"/>', '<itemref idref="nav"/>']
    for ch in CHAPTERS:
        manifest.append(
            f'<item id="{ch["id"]}" href="{ch["file"]}" media-type="application/xhtml+xml"/>'
        )
        spine.append(f'<itemref idref="{ch["id"]}"/>')
    manifest_xml = "\n    ".join(manifest)
    spine_xml = "\n    ".join(spine)
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="pub-id" xml:lang="zh-CN" prefix="schema: http://schema.org/">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="pub-id">{BOOK_ID}</dc:identifier>
    <dc:title id="title">{BOOK_TITLE}</dc:title>
    <meta refines="#title" property="title-type">main</meta>
    <meta refines="#title" property="display-seq">1</meta>
    <dc:creator id="creator">{BOOK_AUTHOR}</dc:creator>
    <meta refines="#creator" property="role" scheme="marc:relators">aut</meta>
    <meta refines="#creator" property="file-as">{BOOK_AUTHOR}</meta>
    <dc:language>zh-CN</dc:language>
    <dc:date>{BOOK_DATE}</dc:date>
    <dc:publisher>{BOOK_AUTHOR}</dc:publisher>
    <dc:description>{BOOK_DESCRIPTION}</dc:description>
    <dc:subject>使用教程</dc:subject>
    <dc:subject>阅读器</dc:subject>
    <dc:subject>中文原创</dc:subject>
    <meta property="dcterms:modified">{BOOK_MODIFIED}</meta>
    <meta property="rendition:layout">reflowable</meta>
    <meta name="cover" content="cover-image"/>
    <meta property="schema:accessMode">textual</meta>
    <meta property="schema:accessMode">visual</meta>
    <meta property="schema:accessModeSufficient">textual</meta>
    <meta property="schema:accessibilityFeature">structuralNavigation</meta>
    <meta property="schema:accessibilityFeature">tableOfContents</meta>
    <meta property="schema:accessibilityFeature">alternativeText</meta>
    <meta property="schema:accessibilityFeature">displayTransformability</meta>
    <meta property="schema:accessibilityHazard">none</meta>
    <meta property="schema:accessibilitySummary">本书为简体中文原创使用教程，可重排阅读，以文字为主。封面图片附描述性替代文本；设有封面、目录、正文、版权页等语义地标，目录层级完整，标题层级连续，表格使用表头单元格并附列标题；正文支持字号缩放，并提供日间、夜间两套高对比度配色；无动态内容、无闪烁。</meta>
  </metadata>
  <manifest>
    {manifest_xml}
  </manifest>
  <spine toc="ncx">
    {spine_xml}
  </spine>
</package>
"""


CONTAINER = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>
"""


def write_epub(out: Path) -> None:
    work = BUILD_DIR / "OEBPS"
    (work / "text").mkdir(parents=True, exist_ok=True)
    (work / "styles").mkdir(parents=True, exist_ok=True)
    (work / "images").mkdir(parents=True, exist_ok=True)

    cover_image(work / "images/cover.jpg")
    (work / "styles/main.css").write_text(CSS, encoding="utf-8")
    (work / "text/cover.xhtml").write_text(cover_xhtml(), encoding="utf-8")
    (work / "text/titlepage.xhtml").write_text(titlepage_xhtml(), encoding="utf-8")
    for ch in CHAPTERS:
        (work / ch["file"]).write_text(chapter_xhtml(ch), encoding="utf-8")
    (work / "nav.xhtml").write_text(nav_xhtml(), encoding="utf-8")
    (work / "toc.ncx").write_text(ncx_xml(), encoding="utf-8")
    (work / "content.opf").write_text(opf_xml(), encoding="utf-8")
    (BUILD_DIR / "META-INF").mkdir(parents=True, exist_ok=True)
    (BUILD_DIR / "META-INF/container.xml").write_text(CONTAINER, encoding="utf-8")

    out.parent.mkdir(parents=True, exist_ok=True)
    tmp = out.with_suffix(".epub.tmp")
    with zipfile.ZipFile(tmp, "w") as z:
        # EPUB 规范：mimetype 必须是第一个条目且不压缩
        info = zipfile.ZipInfo("mimetype", date_time=(2026, 12, 22, 0, 0, 0))
        info.compress_type = zipfile.ZIP_STORED
        z.writestr(info, "application/epub+zip")
        files = ["META-INF/container.xml"]
        files += sorted(
            str(p.relative_to(BUILD_DIR)).replace(os.sep, "/")
            for p in work.rglob("*")
            if p.is_file()
        )
        for rel in files:
            src = BUILD_DIR / rel
            zi = zipfile.ZipInfo(rel, date_time=(2026, 12, 22, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, src.read_bytes())
    tmp.replace(out)
    print(f"wrote {out} ({out.stat().st_size} bytes)")


if __name__ == "__main__":
    write_epub(ASSET_OUT)
