package com.fortresslife.foundlife.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.MonthlyReport
import com.fortresslife.foundlife.data.model.ReportKind
import java.time.LocalDate

/**
 * PDF 导出：使用平台 [PdfDocument] + Canvas 自绘，不引入任何第三方 PDF 库。
 *
 * 理由：iText 为 AGPL（商用需付费授权），PdfBox-Android 体积大且中文字体嵌入繁琐。
 * 平台 API 零依赖、零许可风险，A4 排版能力足够覆盖「检修报告」和「纸质打卡模板」。
 *
 * 单位说明：PdfDocument 的 Canvas 以 1/72 英寸为单位，A4 = 595 × 842。
 * 中文字体使用系统默认 typeface，Android 自带 Noto Sans CJK，无需内置字体文件。
 */
class PdfExporter(private val context: Context) {

    private val pageWidth = 595
    private val pageHeight = 842
    private val margin = 46f
    private val contentBottom = pageHeight - 56f

    private val ink = Color.rgb(38, 38, 38)
    private val muted = Color.rgb(110, 106, 98)
    private val accent = Color.rgb(76, 140, 90)
    private val warn = Color.rgb(179, 57, 47)
    private val rule = Color.rgb(210, 202, 188)

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; textSize = 22f; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }
    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = muted; textSize = 10.5f
    }
    private val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; textSize = 14f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; textSize = 11f
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = muted; textSize = 9f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = rule; strokeWidth = 0.7f
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val warnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = warn; textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun writeReport(uri: Uri, save: GameSave, report: MonthlyReport): Result<Unit> = runCatching {
        val doc = PdfDocument()
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNo).create())
        var canvas = page.canvas
        var y = margin

        fun newPage() {
            drawFooter(canvas, pageNo, report.kind)
            doc.finishPage(page)
            pageNo += 1
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNo).create())
            canvas = page.canvas
            y = margin
        }

        fun ensure(space: Float) {
            if (y + space > contentBottom) newPage()
        }

        // ---------- 页眉 ----------
        canvas.drawText(
            if (report.kind == ReportKind.MONTHLY) "堡垒检修报告" else "季度堡垒评估",
            margin, y + 18f, titlePaint,
        )
        y += 30f
        canvas.drawText("筑基人生 FortressLife · 单机本地生成 · 不构成医疗诊断", margin, y, subtitlePaint)
        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 20f

        // ---------- 基本信息 ----------
        val info = listOf(
            "报告周期" to "${report.periodStart} 至 ${report.periodEnd}",
            "生成时间" to formatTimestamp(report.generatedAt),
            "报告编号" to report.id,
        )
        info.forEach { (k, v) ->
            canvas.drawText(k, margin, y, smallPaint)
            canvas.drawText(v, margin + 64f, y, bodyPaint)
            y += 16f
        }
        y += 10f

        // ---------- 自查数据 ----------
        ensure(120f)
        canvas.drawText("一、自查数据", margin, y, headingPaint)
        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 18f

        val a = report.answers
        val rows = buildList {
            add("睡眠时长" to "${a.sleepHours} 小时")
            add("入睡困难" to "${a.sleepOnsetDifficulty}/5")
            add("日间精力" to "${a.daytimeEnergy}/5")
            add("情绪稳定" to "${a.moodStability}/5")
            add("力量自评" to "${a.strengthSelfRating}/5")
            a.waistCm?.let { add("腰围" to "$it cm") }
            a.skinCondition?.let { add("皮肤状态" to "$it/5") }
            a.hairCondition?.let { add("头发状态" to "$it/5") }
            a.caffeineCupsPerDay?.let { add("咖啡因" to "$it 杯/天") }
            a.alcoholTimesPerWeek?.let { add("饮酒" to "$it 次/周") }
        }
        rows.chunked(2).forEach { pair ->
            ensure(18f)
            pair.forEachIndexed { i, (k, v) ->
                val x = margin + i * 250f
                canvas.drawText(k, x, y, smallPaint)
                canvas.drawText(v, x + 62f, y, bodyPaint)
            }
            y += 18f
        }

        if (!a.note.isNullOrBlank()) {
            y += 4f
            canvas.drawText("备注", margin, y, smallPaint)
            y += 14f
            y = drawParagraph(canvas, a.note, margin, y, pageWidth - margin * 2, bodyPaint, 15f) { newPage() }
        }

        y += 10f

        // ---------- 建议 ----------
        ensure(60f)
        canvas.drawText("二、下月优先调整（最多两条）", margin, y, headingPaint)
        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 18f

        if (report.redFlagHit) {
            ensure(28f)
            canvas.drawText("⚠ 本次自查出现需要就医评估的信号，请优先就诊。", margin, y, warnPaint)
            y += 20f
        }

        report.suggestions.forEachIndexed { index, s ->
            ensure(90f)
            canvas.drawText("${index + 1}. ${s.headline}", margin, y, accentPaint)
            y += 17f
            y = drawParagraph(canvas, "做：${s.doThisWeek}", margin + 10f, y, pageWidth - margin * 2 - 10f, bodyPaint, 15f) {
                newPage()
            }
            y = drawParagraph(canvas, "这周先不做：${s.skipThisWeek}", margin + 10f, y, pageWidth - margin * 2 - 10f, bodyPaint, 15f) {
                newPage()
            }
            y += 10f
        }

        if (report.suggestions.isEmpty()) {
            canvas.drawText("本次没有需要调整的项目。维持现状即可。", margin, y, bodyPaint)
            y += 20f
        }

        // ---------- 声明 ----------
        ensure(96f)
        y += 6f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f
        y = drawParagraph(
            canvas,
            "说明：本报告由本机根据你手动填写的数据生成，不联网、不上传。报告中的建议来自《男性长期保养手册·20岁版》，" +
                "不构成诊断或处方。若出现持续疼痛、明显情绪低落、睡眠障碍超过三个月等情况，请到正规医疗机构就诊。",
            margin, y, pageWidth - margin * 2, smallPaint, 13f,
        ) { newPage() }

        drawFooter(canvas, pageNo, report.kind)
        doc.finishPage(page)

        context.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) }
            ?: error("无法写入所选位置")
        doc.close()
    }

    /**
     * 纸质打卡模板：14 天 × 6 项基础防守的空白表格，打印后手填。
     * v2.0 P1：起始日改为必填，由上层用游戏时钟口径的逻辑日传入，
     * 避免时间被篡改时模板周期与游戏内周期对不上。
     */
    fun writePaperTemplate(uri: Uri, save: GameSave, start: LocalDate): Result<Unit> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        var y = margin

        canvas.drawText("筑基人生 · 纸质闯关模板", margin, y + 18f, titlePaint)
        y += 32f
        canvas.drawText("打印后手填。每天完成一项就打勾，两周后把达成率算出来。", margin, y, subtitlePaint)
        y += 10f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 22f

        canvas.drawText("周期：${start} 至 ${start.plusDays(13)}", margin, y, bodyPaint)
        y += 18f
        canvas.drawText("应急模式：□ 开   □ 关        达成率 = 勾选数 ÷ 应完成数（≥80% 通关）", margin, y, smallPaint)
        y += 20f

        val taskNames = listOf("关灯", "活动", "蛋白", "清洁防晒", "放空", "起身")
        val colDate = margin
        val colStart = margin + 66f
        val colWidth = (pageWidth - margin - colStart) / taskNames.size

        // 表头
        canvas.drawText("日期", colDate, y, smallPaint)
        taskNames.forEachIndexed { i, name ->
            canvas.drawText(name, colStart + i * colWidth + 6f, y, smallPaint)
        }
        y += 6f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f

        repeat(14) { day ->
            if (y > contentBottom - 30f) return@repeat
            val date = start.plusDays(day.toLong())
            canvas.drawText(date.toString().substring(5), colDate, y, bodyPaint)
            repeat(taskNames.size) { i ->
                val x = colStart + i * colWidth + 12f
                canvas.drawRect(x - 5f, y - 8f, x + 5f, y + 2f, linePaint)
            }
            canvas.drawLine(margin, y + 8f, pageWidth - margin, y + 8f, linePaint)
            y += 24f
        }

        y += 16f
        canvas.drawText("本周复盘：", margin, y, headingPaint)
        y += 18f
        repeat(3) {
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 26f
        }

        drawFooter(canvas, 1, ReportKind.MONTHLY)
        doc.finishPage(page)

        context.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) }
            ?: error("无法写入所选位置")
        doc.close()
    }

    private fun drawFooter(canvas: Canvas, pageNo: Int, kind: ReportKind) {
        canvas.drawLine(margin, pageHeight - 48f, pageWidth - margin, pageHeight - 48f, linePaint)
        canvas.drawText(
            "筑基人生 FortressLife · 本地生成 · 第 $pageNo 页",
            margin, pageHeight - 32f, smallPaint,
        )
    }

    /** 按字符折行（中文没有空格，只能逐字测量），返回新的 y */
    private fun drawParagraph(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        width: Float,
        paint: Paint,
        lineHeight: Float,
        onNewPage: (() -> Unit)? = null,
    ): Float {
        var y = startY
        text.split('\n').forEach { paragraph ->
            if (paragraph.isEmpty()) {
                y += lineHeight
                return@forEach
            }
            val line = StringBuilder()
            paragraph.forEach { ch ->
                val candidate = line.toString() + ch
                if (paint.measureText(candidate) > width && line.isNotEmpty()) {
                    canvas.drawText(line.toString(), x, y, paint)
                    y += lineHeight
                    line.clear()
                    if (y > contentBottom) {
                        onNewPage?.invoke()
                        y = margin + lineHeight
                    }
                }
                line.append(ch)
            }
            if (line.isNotEmpty()) {
                canvas.drawText(line.toString(), x, y, paint)
                y += lineHeight
            }
        }
        return y
    }

    private fun formatTimestamp(millis: Long): String = runCatching {
        java.time.Instant.ofEpochMilli(millis)
            .atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }.getOrDefault("-")
}
