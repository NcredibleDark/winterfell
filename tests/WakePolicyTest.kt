package de.dayrecall

fun main() {
    val h = WakePolicy.HOUR
    val now = 100*h
    val sleep = SleepWindow(90*h,98*h)
    check(WakePolicy.choose(listOf(sleep),now,0)?.sameWake == false)
    check(WakePolicy.choose(listOf(SleepWindow(98*h,99*h)),now,0)==null)
    check(WakePolicy.choose(listOf(sleep,SleepWindow(98*h,99*h)),now,0)?.sleep == sleep)
    check(WakePolicy.choose(listOf(sleep),now,97*h)?.sameWake == true)
    check(WakePolicy.choose(listOf(sleep),now,75*h)?.sameWake == false)
    check(WakePolicy.choose(listOf(SleepWindow(40*h,50*h)),now,0)==null)
    check(WakePolicy.choose(listOf(SleepWindow(90*h,101*h)),now,0)==null)
    check(WakePolicy.choose(listOf(sleep),now,99*h)?.sameWake == true)
    check(WakePolicy.choose(listOf(sleep),now,100*h)==null)
    check(WakePolicy.eligible(80*h,false,false,sleep.start))
    check(!WakePolicy.eligible(92*h,false,false,sleep.start))
    check(!WakePolicy.eligible(80*h,true,false,sleep.start))
    check(!WakePolicy.eligible(80*h,false,true,sleep.start))
    println("13 WakePolicy checks passed")
}
