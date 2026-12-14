package com.splitworse.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.splitworse.app.domain.Category
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.Money
import java.io.File
import java.time.LocalDate

/**
 * The group as a spreadsheet: one row per expense/payment with each person's effect
 * (+ = lent, − = borrowed), then a final balance row. Opens in Excel / Google Sheets.
 */
fun groupToCsv(g: Group, nameOf: (String) -> String): String {
    val people = (g.activeMembers.map { it.id } + g.nets().filterValues { it != 0L }.keys).distinct()
    fun cell(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    fun amt(p: Long) = Money.plain(p).let { if (p % 100 == 0L) "$it.00" else it }
    val rows = mutableListOf(listOf("Date", "Description", "Category", "Amount (INR)", "Paid by") + people.map(nameOf))

    data class Line(val day: Long, val created: Long, val cells: List<String>)
    val lines = g.activeExpenses.map { e ->
        Line(
            e.data.epochDay, e.createdAt,
            listOf(
                LocalDate.ofEpochDay(e.data.epochDay).toString(), e.data.description, Category.of(e.data.category).label,
                amt(e.data.amount), e.data.payers.entries.joinToString("; ") { "${nameOf(it.key)} ${amt(it.value)}" },
            ) + people.map { amt(e.effectOn(it)) },
        )
    } + g.activePayments.map { p ->
        Line(
            p.epochDay, p.createdAt,
            listOf(LocalDate.ofEpochDay(p.epochDay).toString(), "Payment: ${nameOf(p.from)} → ${nameOf(p.to)}", "Payment", amt(p.amount), nameOf(p.from)) +
                people.map { amt(if (it == p.from) p.amount else if (it == p.to) -p.amount else 0L) },
        )
    }
    lines.sortedWith(compareBy<Line> { it.day }.thenBy { it.created }).forEach { rows += it.cells }
    val nets = g.nets()
    rows += listOf("", "Balance (+ gets back, − owes)", "", "", "") + people.map { amt(nets[it] ?: 0L) }
    return rows.joinToString("\r\n") { r -> r.joinToString(",") { cell(it) } } + "\r\n"
}

/** Writes the CSV to the app's cache and opens the share sheet (WhatsApp, Drive, email…). */
fun shareCsv(context: Context, g: Group, nameOf: (String) -> String) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val safeName = g.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "group" }
    val file = File(dir, "$safeName ${LocalDate.now()}.csv")
    file.writeText("﻿" + groupToCsv(g, nameOf)) // BOM so Excel shows ₹ and names correctly
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, "${g.name} expenses").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Export ${g.name}"))
}
