package com.jogic.studio
import kotlin.math.abs
fun main() {
    fun near(a: Float,b: Float) = check(abs(a-b)<0.0001f) { "$a != $b" }
    val f=FadeEnvelope(10000,500,800,1f)
    near(f.gainAt(0),0f); near(f.gainAt(250),0.5f); near(f.gainAt(500),1f)
    near(f.gainAt(9200),1f); near(f.gainAt(9600),0.5f); near(f.gainAt(10000),0f)
    val no=FadeEnvelope(1000,0,0,0.7f)
    near(no.gainAt(0),0.7f); near(no.gainAt(1000),0.7f)
    val short=FadeEnvelope(1000,3000,3000,1f)
    near(short.gainAt(0),0f); near(short.gainAt(500),1f); near(short.gainAt(1000),0f)
    val fadeOutOnly=FadeEnvelope(1000,0,500,0.8f)
    near(fadeOutOnly.gainAt(0),0.8f); near(fadeOutOnly.gainAt(750),0.4f); near(fadeOutOnly.gainAt(1000),0f)
    val fadeInOnly=FadeEnvelope(1000,500,0,0.8f)
    near(fadeInOnly.gainAt(0),0f); near(fadeInOnly.gainAt(250),0.4f); near(fadeInOnly.gainAt(1000),0.8f)
    for(t in 0L..500L) check(f.gainAt(t) in 0f..1f && f.gainAt(t+1)>=f.gainAt(t))
    for(t in 9200L..10000L) check(f.gainAt(t) in 0f..1f && f.gainAt(t+1)<=f.gainAt(t))
    println("PASS: smooth gain, both edges, independent fades, clipped duration, volume and monotonicity")
}
