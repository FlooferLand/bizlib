package com.flooferland.bizlib.nrbf

import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

sealed class NrbfItem<V: Any> : INrbfData<V> {
	companion object {
		private infix fun Byte.shouldBe(b: Byte) {
			if (this != b) error("ID $this != $b")
		}
	}

	//region Primitives
	data object SingleByte : NrbfItem<Byte>() {
		override fun encode(s: DataOutputStream, value: Byte) {
			s.writeByte(value.toInt())
		}

		override fun decode(s: DataInputStream): Byte {
			return s.readByte()
		}
	}
	data class Bytes(val size: Int) : NrbfItem<ByteArray>() {
		override fun encode(s: DataOutputStream, value: ByteArray) {
			s.write(value)
		}
		override fun decode(s: DataInputStream): ByteArray {
			return s.readNBytes(size)
		}
	}
	data object Int32 : NrbfItem<Int>() {
		override fun encode(s: DataOutputStream, value: Int) {
			val bytes = ByteBuffer.allocate(Int.SIZE_BYTES)
				.order(ByteOrder.LITTLE_ENDIAN)
				.putInt(value).array()
			s.write(bytes)
		}
		override fun decode(s: DataInputStream): Int {
			return ByteBuffer.wrap(s.readNBytes(Int.SIZE_BYTES)).order(ByteOrder.LITTLE_ENDIAN).getInt()
		}
	}
    data object Str : NrbfItem<String>() {
        override fun encode(s: DataOutputStream, value: String) {
            val bytes = Charsets.UTF_8.encode(value).array()
            SingleByte.encode(s, bytes.size.toByte())
            Bytes(bytes.size).encode(s, bytes)
        }
        override fun decode(s: DataInputStream): String {
            val size = SingleByte.decode(s)
            return Charsets.UTF_8.decode(ByteBuffer.wrap(s.readNBytes(size.toInt()))).toString()
        }
    }
	//endregion

	//region IDs
	data object LibraryId : NrbfItem<Int>() {
		override fun encode(s: DataOutputStream, value: Int) {
			Int32.encode(s, value)
		}
		override fun decode(s: DataInputStream): Int {
			return Int32.decode(s)
		}
	}
	data object ObjectId : NrbfItem<Int>() {
		override fun encode(s: DataOutputStream, value: Int) {
			Int32.encode(s, value)
		}
		override fun decode(s: DataInputStream): Int {
			return Int32.decode(s)
		}
	}
	//endregion

	//region Sections
	object ArrayInfo : NrbfItem<ArrayInfo.Params>() {
		class Params(val id: Int, val size: Int)
		override fun encode(s: DataOutputStream, value: Params) {
			ObjectId.encode(s, value.id)
			Int32.encode(s, value.size)
		}
		override fun decode(s: DataInputStream) = Params(
			id = ObjectId.decode(s),
			size = Int32.decode(s)
		)
	}
	object ArraySinglePrimitive : NrbfItem<ArraySinglePrimitive.Params>() {
		class Params(val info: ArrayInfo.Params, val type: PrimitiveType, val bytes: ByteArray)
		override fun encode(s: DataOutputStream, value: Params) {
			SingleByte.encode(s, RecordType.ArraySinglePrimitive.id.toByte())
			ArrayInfo.encode(s, value.info)
			SingleByte.encode(s, value.type.id.toByte())
			Bytes(value.bytes.size).encode(s, value.bytes)
		}
		override fun decode(s: DataInputStream): Params {
			SingleByte.decode(s) shouldBe RecordType.ArraySinglePrimitive.id.toByte()
			val info = ArrayInfo.decode(s)
			val type = PrimitiveType.fromId(SingleByte.decode(s).toInt())
			val bytes = Bytes(info.size).decode(s)
			return Params(info, type, bytes)
		}
	}
	object SerializationHeader : NrbfItem<SerializationHeader.Params>() {
		class Params(val rootId: Int = 1, val headerId: Int = -1, val majorVersion: Int = 1, val minorVersion: Int = 0)
		override fun encode(s: DataOutputStream, value: Params) {
			SingleByte.encode(s, RecordType.SerializedStreamHeader.id.toByte())
			Int32.encode(s, value.rootId)
			Int32.encode(s, value.headerId)
			Int32.encode(s, value.majorVersion)
			Int32.encode(s, value.minorVersion)
		}
		override fun decode(s: DataInputStream): Params {
			SingleByte.decode(s) shouldBe RecordType.SerializedStreamHeader.id.toByte()
			return Params(
				rootId = Int32.decode(s),
				headerId = Int32.decode(s),
				majorVersion = Int32.decode(s),
				minorVersion = Int32.decode(s)
			)
		}
	}
	object BinaryLibrary : NrbfItem<BinaryLibrary.Params>() {
		class Params(val assemblyId: Int, val text: String)
		override fun encode(s: DataOutputStream, value: Params) {
			SingleByte.encode(s, RecordType.BinaryLibrary.id.toByte())
			LibraryId.encode(s, value.assemblyId)
			Str.encode(s, value.text)
		}
		override fun decode(s: DataInputStream): Params {
			SingleByte.decode(s) shouldBe RecordType.BinaryLibrary.id.toByte()
			return Params(
				assemblyId = LibraryId.decode(s),
				text = Str.decode(s)
			)
		}
	}
	//endregion

	//region Class
	object ClassInfo : NrbfItem<ClassInfo.Params>() {
		class Params(val name: String, val objectId: Int, val members: List<String>)
		override fun encode(s: DataOutputStream, value: Params) {
			ObjectId.encode(s, value.objectId)
			Str.encode(s, value.name)
			Int32.encode(s, value.members.size)
			value.members.forEach { Str.encode(s, it) }
		}
		override fun decode(s: DataInputStream): Params {
			val id = ObjectId.decode(s)
			val name = Str.decode(s)
			val size = Int32.decode(s)
			val members = (0..size).map { Str.decode(s) }
			return Params(name, id, members)
		}
	}

	object ClassWithMembersAndTypes : NrbfItem<ClassWithMembersAndTypes.Params>() {
		class Params(val name: String, val assemblyId: Int, val objectId: Int, val members: List<NrbfMember>)
		override fun encode(s: DataOutputStream, value: Params) {
			SingleByte.encode(s, RecordType.ClassWithMembersAndTypes.id.toByte())
			ClassInfo.encode(s, ClassInfo.Params(value.name, value.objectId, value.members.map { it.name }))
			run { // MemberTypeInfo
				value.members.forEach { SingleByte.encode(s, it.binaryType.id.toByte()) }
				value.members.forEach { SingleByte.encode(s, it.valueType.id.toByte()) }
			}
			LibraryId.encode(s, value.assemblyId)

		}
		override fun decode(s: DataInputStream): Params {
			SingleByte.decode(s) shouldBe RecordType.ClassWithMembersAndTypes.id.toByte()
			val info = ClassInfo.decode(s)
			val members = run { // MemberTypeInfo
				val binaryTypes = info.members.map { SingleByte.decode(s) }
				val valueTypes = info.members.map { SingleByte.decode(s) }
				info.members.zip(binaryTypes).zip(valueTypes) { (name, binaryType), valueType ->
					NrbfMember(name, BinaryType.fromId(binaryType.toInt()), PrimitiveType.fromId(valueType.toInt()))
				}
			}
			val assemblyId = LibraryId.decode(s)
			return Params(info.name, assemblyId, info.objectId, members)
		}
	}
	//endregion
}
