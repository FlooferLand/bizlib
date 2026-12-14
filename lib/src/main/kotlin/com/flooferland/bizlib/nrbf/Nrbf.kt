package com.flooferland.bizlib.nrbf

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

class Nrbf<T>(val assemblyName: String) {
    private val messageEnd: Byte = 0x0B

    fun write(output: OutputStream, value: T, encoder: (DataOutputStream, T) -> Unit) {
        val s = DataOutputStream(output)

        NrbfItem.SerializationHeader.encode(s, NrbfItem.SerializationHeader.Params())
        encoder(s, value)
        NrbfItem.SingleByte.encode(s, messageEnd)
    }

    fun read(input: InputStream, decoder: (DataInputStream) -> T): T {
        val s = DataInputStream(input)
        return decoder(s).also { NrbfItem.SingleByte.decode(s) }
    }
}