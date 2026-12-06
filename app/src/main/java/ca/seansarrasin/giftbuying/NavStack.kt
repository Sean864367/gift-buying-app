package ca.seansarrasin.giftbuying

/**
 * Back-navigation history for the person views (pure logic; JVM-tested).
 *
 * The activity shows one person's gift row at a time. Switching person
 * pushes the person being left onto this stack; Android back pops the
 * most recently left person and shows them again. An empty stack means
 * the user is at the root view — back there asks before leaving the app
 * (Sean's standing back-navigation rule, Dec 6, 2026).
 */
class NavStack {

    private val stack = ArrayDeque<String>()

    val isEmpty: Boolean get() = stack.isEmpty()

    val size: Int get() = stack.size

    /** Record leaving [current] for [next]; staying put records nothing. */
    fun push(current: String, next: String) {
        if (current != next) stack.addLast(current)
    }

    /** The person back should return to, or null when already at the root. */
    fun pop(): String? = stack.removeLastOrNull()
}
