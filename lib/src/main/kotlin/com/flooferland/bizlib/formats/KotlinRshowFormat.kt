package com.flooferland.bizlib.formats

import com.flooferland.bizlib.IShowFormat
import com.flooferland.bizlib.RawShowData
import com.flooferland.bizlib.nrbf.Nrbf
import com.flooferland.bizlib.nrbf.NrbfItem.*
import java.io.InputStream
import java.io.OutputStream

class KotlinRshowFormat : IShowFormat {
    val nrbf = Nrbf<RawShowData>("Assembly-CSharp")

    override fun read(stream: InputStream): RawShowData {
        return nrbf.read(stream) { s ->
	        val header = SerializationHeader.decode(s)
            val library = BinaryLibrary.decode(s)
            val clazz = ClassWithMembersAndTypes.decode(s)

            val audio = ArraySinglePrimitive.decode(s)
            val signal = ArraySinglePrimitive.decode(s)
            val video = ArraySinglePrimitive.decode(s)

            RawShowData(
                signal = intArrayOf(67, 69, 420, 46),
                audio = audio.bytes,
                video = video.bytes
            )
        }
    }

    override fun write(stream: OutputStream, data: RawShowData) {

    }
}