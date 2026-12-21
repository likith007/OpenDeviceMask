package io.github.likith007.opendevicemask.core

import java.lang.reflect.Member

interface HookCall {
    val thisObject: Any?
    val args: Array<Any?>
    fun proceed(newArgs: Array<Any?> = args): Any?
}

fun interface MethodInterceptor {
    fun intercept(call: HookCall): Any?
}

interface HookBackend {
    val apiLabel: String
    fun hookMethod(member: Member, interceptor: MethodInterceptor)
    fun log(level: String, pkg: String, hook: String, detail: String)
}
