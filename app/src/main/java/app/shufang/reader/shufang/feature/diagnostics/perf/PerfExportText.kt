package app.shufang.reader.shufang.feature.diagnostics.perf

/** TXT 纯文本摘要渲染（纯简体中文；所有文本字段导出前再次脱敏）。 */
internal fun renderPerfTxt(
    snapshot: PerfMonitorSnapshot,
    meta: PerfExportMeta,
    redactor: PerfRedactor
): String {
    val out = StringBuilder()
    out.append("随身书房 · 性能监测报告（TXT）\n")
    out.append("生成时间: ").append(PerfExportFormatting.formatLocalTime(meta.exportedAt))
        .append(" (").append(PerfExportFormatting.formatIso(meta.exportedAt)).append(")\n")
    out.append("App 版本: ").append(meta.appVersion).append("\n")
    out.append("设备: ").append(meta.deviceModel).append("\n")
    out.append("系统: ").append(meta.androidVersion).append("\n")
    out.append("性能监测总开关: ").append(if (snapshot.enabled) "开启" else "关闭").append("\n")
    out.append("当前是否记录: ").append(if (snapshot.recording) "是" else "否").append("\n")
    out.append("日志中心总开关: ").append(if (snapshot.gateOpen) "开启" else "关闭").append("\n")
    out.append("缓冲记录总数: ").append(snapshot.totalBufferedRecords).append(" 条\n")
    out.append("脱敏说明: ").append(PERF_PRIVACY_NOTE).append("\n\n")
    appendStartupTxt(out, snapshot.startups)
    appendBookOpenTxt(out, snapshot.bookOpens, redactor)
    appendFrameTxt(out, snapshot)
    appendMemoryTxt(out, snapshot.memories)
    appendStallTxt(out, snapshot, redactor)
    appendNetworkTxt(out, snapshot, redactor)
    return out.toString()
}

private fun appendStartupTxt(out: StringBuilder, records: List<StartupRecord>) {
    out.append("==================== 一、启动耗时 ====================\n")
    if (records.isEmpty()) {
        out.append("（无记录）\n\n")
        return
    }
    out.append("记录: ").append(records.size).append(" 条\n")
    records.forEachIndexed { index, record ->
        out.append("[").append(index + 1).append("] ")
            .append(PerfExportFormatting.formatLocalTime(record.timestamp)).append("  ")
            .append(record.kind.displayName)
            .append(" · TTID ").append(record.ttidMs).append(" ms")
            .append(" · TTFD ").append(record.ttfdMs).append(" ms\n")
    }
    out.append('\n')
}

private fun appendBookOpenTxt(out: StringBuilder, records: List<BookOpenRecord>, redactor: PerfRedactor) {
    out.append("==================== 二、开书与解析耗时 ====================\n")
    if (records.isEmpty()) {
        out.append("（无记录）\n\n")
        return
    }
    out.append("记录: ").append(records.size).append(" 条\n")
    records.forEachIndexed { index, record ->
        val hash = record.bookIdHash?.takeIf { it.isNotBlank() }?.let { redactor.ensureBookIdHash(it) } ?: "—"
        out.append("[").append(index + 1).append("] ")
            .append(PerfExportFormatting.formatLocalTime(record.timestamp)).append("  ")
            .append(record.format.displayName).append(" · ")
            .append(record.webViewState.displayName).append(" · ")
            .append(PerfExportFormatting.formatBytes(record.fileSizeBytes)).append(" · ")
            .append(record.wordCount).append(" 字\n")
        out.append("    磁盘 ").append(record.diskReadMs).append(" ms · 解析 ").append(record.parseMs)
            .append(" ms · 水合 ").append(record.hydrateMs).append(" ms · 首屏 ")
            .append(record.firstVisibleMs).append(" ms · 合计 ").append(record.totalMs)
            .append(" ms · 书籍哈希 ").append(hash).append("\n")
    }
    out.append('\n')
}

private fun appendFrameTxt(out: StringBuilder, snapshot: PerfMonitorSnapshot) {
    val stats = snapshot.frameStats
    out.append("==================== 三、渲染掉帧 ====================\n")
    out.append("缓冲帧样本: ").append(stats.sampleCount).append(" 帧 · 累计帧数: ").append(stats.totalFrames)
        .append(" · 掉帧帧数: ").append(stats.jankFrames).append("\n")
    out.append("掉帧率: ").append(PerfExportFormatting.formatTwoDecimals(stats.jankRatePercent))
        .append("% · 刷新率: ").append(PerfExportFormatting.formatRefreshHz(stats.refreshHz)).append(" Hz")
        .append(" · 连续掉帧峰值: ").append(stats.maxConsecutiveJank).append("\n")
    out.append("P50: ").append(PerfExportFormatting.formatOneDecimal(stats.p50Ms)).append(" ms")
        .append(" · P95: ").append(PerfExportFormatting.formatOneDecimal(stats.p95Ms)).append(" ms")
        .append(" · P99: ").append(PerfExportFormatting.formatOneDecimal(stats.p99Ms)).append(" ms")
        .append(" · >100ms 慢帧: ").append(snapshot.slowFrameCount).append(" 次\n")
    if (stats.sampleCount == 0) out.append("（暂无帧样本）\n")
    out.append('\n')
}

private fun appendMemoryTxt(out: StringBuilder, records: List<MemorySnapshot>) {
    out.append("==================== 四、内存与 GC ====================\n")
    val latest = records.lastOrNull()
    if (latest == null) {
        out.append("（无记录）\n\n")
        return
    }
    out.append("记录: ").append(records.size).append(" 条\n")
    out.append("最近采样: ").append(PerfExportFormatting.formatLocalTime(latest.timestamp)).append("\n")
    out.append("    Java Heap: ").append(PerfExportFormatting.formatBytes(latest.javaHeapUsedBytes))
        .append(" / ").append(PerfExportFormatting.formatBytes(latest.javaHeapMaxBytes)).append("\n")
    out.append("    Native Heap: ").append(PerfExportFormatting.formatBytes(latest.nativeHeapUsedBytes)).append("\n")
    out.append("    可用内存: ").append(PerfExportFormatting.formatBytes(latest.availableBytes))
        .append(" / ").append(PerfExportFormatting.formatBytes(latest.totalBytes)).append("\n")
    out.append("    GC: ").append(latest.gcCount).append(" 次 · 累计停顿 ").append(latest.gcTimeMs).append(" ms\n")
    out.append("    可用内存低水位警戒: ").append(if (latest.lowMemory) "是" else "否").append("\n\n")
}

private fun appendStallTxt(out: StringBuilder, snapshot: PerfMonitorSnapshot, redactor: PerfRedactor) {
    out.append("==================== 五、主线程卡顿与慢 I/O ====================\n")
    out.append("主线程阻塞: ").append(snapshot.mainThreadBlockCount).append(" 次")
        .append(" · 慢 I/O: ").append(snapshot.slowIoCount).append(" 次")
        .append(" · 慢帧: ").append(snapshot.slowFrameCount).append(" 次\n")
    if (snapshot.stalls.isEmpty()) {
        out.append("（无记录）\n\n")
        return
    }
    snapshot.stalls.forEachIndexed { index, record ->
        out.append("[").append(index + 1).append("] ")
            .append(PerfExportFormatting.formatLocalTime(record.timestamp)).append("  ")
            .append(record.kind.displayName)
        record.category?.let { out.append("（").append(it.displayName).append("）") }
        out.append(" · ").append(redactor.sanitizeText(record.operation, PerfRedactor.OPERATION_LIMIT))
            .append(" · ").append(record.durationMs).append(" ms（阈值 ")
            .append(record.thresholdMs).append(" ms）\n")
        val summary = redactor.sanitizeText(record.summary, PerfRedactor.DEFAULT_TEXT_LIMIT)
        if (summary.isNotBlank()) {
            summary.split('\n').forEach { line -> out.append("    ").append(line).append("\n") }
        }
    }
    out.append('\n')
}

private fun appendNetworkTxt(out: StringBuilder, snapshot: PerfMonitorSnapshot, redactor: PerfRedactor) {
    out.append("==================== 六、网络与发热 ====================\n")
    out.append("网络记录: ").append(snapshot.network.size).append(" 条\n")
    snapshot.network.forEachIndexed { index, record ->
        out.append("[").append(index + 1).append("] ")
            .append(PerfExportFormatting.formatLocalTime(record.timestamp)).append("  ")
            .append(redactor.sanitizeText(record.method, PerfRedactor.METHOD_LIMIT)).append(" ")
            .append(redactor.sanitizeHost(record.host)).append(redactor.sanitizeText(record.path, PerfRedactor.PATH_LIMIT))
            .append(" · ").append(record.statusCode?.toString() ?: "网络异常")
        if (record.failed) out.append(" · 失败")
        out.append("\n    合计 ").append(record.totalMs).append(" ms")
        record.dnsMs?.let { out.append(" · DNS ").append(it).append(" ms") }
        record.connectMs?.let { out.append(" · 连接 ").append(it).append(" ms") }
        record.tlsMs?.let { out.append(" · TLS ").append(it).append(" ms") }
        record.sendMs?.let { out.append(" · 发送 ").append(it).append(" ms") }
        record.ttfbMs?.let { out.append(" · 首包 ").append(it).append(" ms") }
        record.transferMs?.let { out.append(" · 传输 ").append(it).append(" ms") }
        out.append('\n')
        record.errorSummary?.let { error ->
            out.append("    错误: ").append(redactor.sanitizeText(error, PerfRedactor.DEFAULT_TEXT_LIMIT)).append("\n")
        }
    }
    if (snapshot.network.isEmpty()) out.append("（无网络记录）\n")
    out.append('\n')
    val latestThermal = snapshot.latestThermal
    if (latestThermal == null) {
        out.append("发热状态: 暂无记录（正常）\n")
    } else {
        out.append("发热状态: ").append(ThermalStatuses.label(latestThermal.status))
            .append("（状态 ").append(latestThermal.status).append("，")
            .append(if (latestThermal.throttling) "已降频" else "未降频").append("）\n")
        out.append("发热记录: ").append(snapshot.thermal.size).append(" 条\n")
    }
}

