package ru.ithub.desk.report

import ru.ithub.desk.ticket.Priority
import ru.ithub.desk.ticket.Status

data class Summary(
    val total: Int,
    val byStatus: Map<Status, Int>,
    val byPriority: Map<Priority, Int>,
    val overdue: Int,
    val averageResolutionSeconds: Double?,
)
