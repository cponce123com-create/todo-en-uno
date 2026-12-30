package pe.todoenuno.daily

import androidx.compose.runtime.Composable

@Composable
fun DailyToolsScreen(id: String) {
    when (id) {
        "reminders" -> RemindersScreen()
        "lists" -> ChecklistsScreen()
        "expenses" -> ExpensesScreen()
        "sos" -> EmergencyScreen()
        "readaloud" -> ReadAloudScreen()
        "decide" -> DecideScreen()
        else -> error("Daily tool is not registered: $id")
    }
}
