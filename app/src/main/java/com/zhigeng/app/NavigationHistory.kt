package com.zhigeng.app

/**
 * 应用内页面栈，不依赖 Android 组件，便于用 JVM 单测覆盖系统返回键规则。
 *
 * 平台、备忘两个根标签按返回先回作业首页；作业首页再按返回才交给系统退出。
 */
class NavigationHistory {
    private val stack = mutableListOf<Screen>(Screen.Home)

    val current: Screen
        get() = stack.last()

    val canGoBack: Boolean
        get() = stack.size > 1 || current != Screen.Home

    fun push(target: Screen) {
        if (target != current) stack.add(target)
    }

    fun reset(target: Screen) {
        stack.clear()
        stack.add(target)
    }

    /** 新建页保存后直接改成详情页，避免返回时又回到已经提交的表单。 */
    fun replaceTop(target: Screen) {
        stack.removeAt(stack.lastIndex)
        stack.add(target)
    }

    fun back(): Boolean {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
            return true
        }
        if (current != Screen.Home) {
            reset(Screen.Home)
            return true
        }
        return false
    }
}
