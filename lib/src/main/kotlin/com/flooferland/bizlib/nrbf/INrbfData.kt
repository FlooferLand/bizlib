package com.flooferland.bizlib.nrbf

import java.io.DataInputStream
import java.io.DataOutputStream

interface INrbfData<V: Any> {
    fun encode(s: DataOutputStream, value: V)
    fun decode(s: DataInputStream): V
}