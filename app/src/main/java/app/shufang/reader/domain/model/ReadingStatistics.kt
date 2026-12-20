package app.shufang.reader.domain.model

data class ReadingStatistics(
    val todayReadingTime: Long,
    val monthlyReadingTime: Long,
    val dailyGoal: Int,
    val goalProgress: Float
)
