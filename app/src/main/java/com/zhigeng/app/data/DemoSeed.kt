package com.zhigeng.app.data

import com.zhigeng.app.domain.Formats
import com.zhigeng.app.domain.NoticeParser
import com.zhigeng.app.domain.ProposalFactory
import com.zhigeng.app.model.AppState
import com.zhigeng.app.model.AuditEvent
import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.EventType
import com.zhigeng.app.model.Notice
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.model.Task
import com.zhigeng.app.model.TaskStatus
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * 首次打开的演示数据。所有日期都相对当前日期生成，不会过期；
 * 任务和通知标题都带“演示”标记，首页有“清空演示”入口。
 * 新用户清空后新建的任务 origin=USER，不再被当作演示数据。
 */
object DemoSeed {
    private val compactNoticeDate = DateTimeFormatter.ofPattern("M月d日HH:mm")

    fun build(parser: NoticeParser, now: Long): AppState {
        val base: LocalDateTime = Formats.local(now)
        fun at(days: Long, hour: Int, minute: Int): Long =
            Formats.millis(base.toLocalDate().plusDays(days).atTime(hour, minute))

        fun noticeDate(millis: Long): String = Formats.local(millis).format(compactNoticeDate)
        fun event(type: EventType, taskId: String, title: String, detail: String, at: Long, undone: Boolean = false): AuditEvent =
            AuditEvent(UUID.randomUUID().toString(), taskId, null, type, title, detail, at, undone)

        val t1 = Task(
            id = "demo_se",
            title = "迭代二报告",
            course = "软件工程课程设计",
            dueAt = at(2, 23, 59),
            requirement = "提交迭代二报告 PDF：需求追踪矩阵、类图、接口设计与测试记录。",
            status = TaskStatus.NOT_STARTED,
            origin = "DEMO",
            createdAt = at(-5, 10, 0),
            updatedAt = now,
        )
        val t2 = Task(
            id = "demo_net",
            title = "实验三 · 抓包与协议分析",
            course = "计算机网络",
            dueAt = at(1, 18, 0),
            requirement = "完成 Wireshark 抓包，回答实验指导书第 3–5 题。",
            status = TaskStatus.IN_PROGRESS,
            origin = "DEMO",
            createdAt = at(-4, 9, 0),
            updatedAt = now,
        )
        val t3 = Task(
            id = "demo_en",
            title = "线上单元测验（Unit 5）",
            course = "大学英语",
            dueAt = at(1, 22, 0),
            requirement = "完成 Unit 5 线上单元测验，限时 20 分钟。",
            status = TaskStatus.NOT_STARTED,
            origin = "DEMO",
            createdAt = at(-3, 14, 0),
            updatedAt = now,
        )
        val t4 = Task(
            id = "demo_ds",
            title = "实验报告四",
            course = "数据结构",
            dueAt = at(6, 20, 0),
            requirement = "提交 PDF：实验四报告 + 源程序 + 运行截图，文件不超过 20 MB。",
            status = TaskStatus.SUBMITTED_PENDING,
            origin = "DEMO",
            createdAt = at(-6, 12, 0),
            updatedAt = at(-3, 21, 0),
        )
        val t5 = Task(
            id = "demo_career",
            title = "生涯人物访谈",
            course = "大学生职业发展",
            dueAt = at(-1, 18, 0),
            requirement = "完成 1000 字访谈记录，附受访者授权书。",
            status = TaskStatus.DONE,
            origin = "DEMO",
            createdAt = at(-8, 9, 0),
            updatedAt = at(-2, 16, 0),
        )
        val t6 = Task(
            id = "demo_math",
            title = "习题课作业 · 第 6 章",
            course = "线性代数",
            dueAt = at(3, 12, 0),
            requirement = "完成教材第 6 章课后习题 3、5、8，写明推导步骤。",
            status = TaskStatus.IN_PROGRESS,
            origin = "DEMO",
            createdAt = at(-2, 16, 0),
            updatedAt = now,
        )

        val tasks = listOf(t1, t2, t3, t4, t5, t6)
        val notices = mutableListOf<Notice>()
        val proposals = mutableListOf<ChangeProposal>()

        fun pending(task: Task, source: String, body: String, receivedAt: Long): ChangeProposal {
            val parsed = requireNotNull(parser.parse(body, receivedAt)) { "演示通知应能被本地提取器识别" }
            val notice = Notice(UUID.randomUUID().toString(), task.id, source, body, receivedAt, receivedAt)
            val proposal = ProposalFactory.build(task, notice, parsed, createdAt = receivedAt).copy(status = ProposalStatus.PENDING)
            notices += notice
            proposals += proposal
            return proposal
        }

        pending(
            t1,
            "软件工程课程群（演示）",
            "【演示 · 软件工程课程群】因机房检修，迭代二报告截止时间由${noticeDate(t1.dueAt!!)}顺延至${noticeDate(at(4, 18, 0))}。请按新时间提交，其余要求不变。",
            at(0, 9, 20),
        )
        pending(
            t2,
            "学习通通知（演示）",
            "【演示 · 学习通】计算机网络实验三因实验室开放安排，截止时间推迟至${noticeDate(at(3, 18, 0))}。请同学们留意。",
            at(0, 8, 10),
        )
        pending(
            t2,
            "计网班级群（演示）",
            "【演示 · 计网班级群】接任课教师确认：实验三截止时间仍为${noticeDate(t2.dueAt!!)}，此前延期通知作废。",
            at(0, 13, 5),
        )
        pending(
            t3,
            "大学英语课程群（演示）",
            "【演示 · 大学英语课程群】本周线上单元测验取消，不计入平时分，无需提交。请相互转告。",
            at(0, 12, 30),
        )

        val events = mutableListOf(
            event(EventType.TASK_CREATED, t1.id, "新建任务 · ${t1.title}", "当前截止：${Formats.dueLabel(t1.dueAt, base.year)}；状态：待开始。", t1.createdAt),
            event(EventType.TASK_CREATED, t2.id, "新建任务 · ${t2.title}", "当前截止：${Formats.dueLabel(t2.dueAt, base.year)}；状态：待开始。", t2.createdAt),
            event(EventType.TASK_CREATED, t3.id, "新建任务 · ${t3.title}", "当前截止：${Formats.dueLabel(t3.dueAt, base.year)}；状态：待开始。", t3.createdAt),
            event(EventType.TASK_CREATED, t4.id, "新建任务 · ${t4.title}", "当前截止：${Formats.dueLabel(t4.dueAt, base.year)}；状态：待开始。", t4.createdAt),
            event(EventType.TASK_CREATED, t5.id, "新建任务 · ${t5.title}", "当前截止：${Formats.dueLabel(t5.dueAt, base.year)}；状态：待开始。", t5.createdAt),
            event(EventType.TASK_CREATED, t6.id, "新建任务 · ${t6.title}", "当前截止：${Formats.dueLabel(t6.dueAt, base.year)}；状态：待开始。", t6.createdAt),
            event(EventType.STATUS_CHANGED, t4.id, "状态更新 · 进行中 → 已交 · 待确认", "你手动标记为“已交 · 待确认”，这是自述状态；平台或老师的回执仍待核对。", at(-3, 21, 0)),
            event(EventType.STATUS_CHANGED, t5.id, "状态更新 · 已交 · 待确认 → 已完成", "你已核对平台或老师的回执，确认任务完成。", at(-2, 16, 0)),
        ).sortedBy { it.createdAt }.toMutableList()

        return AppState(tasks = tasks, notices = notices, proposals = proposals, events = events, demoMode = true)
    }
}
