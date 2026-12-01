package com.create.core.chat

/**
 * Diff línea a línea (LCS) para previsualizar cambios del editor y de parches
 * del agente. Puro y testeable en JVM.
 */
object LineDiff {

    enum class Type { ADDED, REMOVED, CONTEXT }

    data class DiffLine(val type: Type, val text: String, val oldLine: Int?, val newLine: Int?)

    fun diff(oldText: String, newText: String): List<DiffLine> {
        val oldLines = if (oldText.isEmpty()) emptyList() else oldText.split('\n')
        val newLines = if (newText.isEmpty()) emptyList() else newText.split('\n')
        val lcs = lcsTable(oldLines, newLines)

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < oldLines.size && j < newLines.size) {
            when {
                oldLines[i] == newLines[j] -> {
                    result += DiffLine(Type.CONTEXT, oldLines[i], i + 1, j + 1)
                    i++
                    j++
                }
                lcs[i + 1][j] >= lcs[i][j + 1] -> {
                    result += DiffLine(Type.REMOVED, oldLines[i], i + 1, null)
                    i++
                }
                else -> {
                    result += DiffLine(Type.ADDED, newLines[j], null, j + 1)
                    j++
                }
            }
        }
        while (i < oldLines.size) {
            result += DiffLine(Type.REMOVED, oldLines[i], i + 1, null)
            i++
        }
        while (j < newLines.size) {
            result += DiffLine(Type.ADDED, newLines[j], null, j + 1)
            j++
        }
        return result
    }

    private fun lcsTable(oldLines: List<String>, newLines: List<String>): Array<IntArray> {
        val table = Array(oldLines.size + 1) { IntArray(newLines.size + 1) }
        for (i in oldLines.size - 1 downTo 0) {
            for (j in newLines.size - 1 downTo 0) {
                table[i][j] = if (oldLines[i] == newLines[j]) {
                    table[i + 1][j + 1] + 1
                } else {
                    maxOf(table[i + 1][j], table[i][j + 1])
                }
            }
        }
        return table
    }
}
