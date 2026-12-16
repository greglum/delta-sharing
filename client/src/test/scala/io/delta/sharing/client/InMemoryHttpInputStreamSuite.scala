/*
 * Copyright (2021) The Delta Lake Project Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.delta.sharing.client

import java.io.EOFException
import java.nio.charset.StandardCharsets
import java.nio.file.Files

import org.apache.spark.SparkFunSuite

class InMemoryHttpInputStreamSuite extends SparkFunSuite {

  private def withTestStream(content: String)(f: InMemoryHttpInputStream => Unit): Unit = {
    val tempFile = Files.createTempFile("in-memory-http-stream", ".bin")
    try {
      Files.write(tempFile, content.getBytes(StandardCharsets.UTF_8))
      val stream = new InMemoryHttpInputStream(tempFile.toUri)
      try {
        f(stream)
      } finally {
        stream.close()
      }
    } finally {
      Files.deleteIfExists(tempFile)
    }
  }

  test("seek rejects out-of-bounds positions and positioned read past EOF returns -1") {
    withTestStream("abc") { stream =>
      stream.seek(1L)
      assert(stream.getPos == 1L)

      intercept[EOFException] {
        stream.seek(-1L)
      }
      assert(stream.getPos == 1L)

      intercept[EOFException] {
        stream.seek(4L)
      }
      assert(stream.getPos == 1L)

      intercept[EOFException] {
        stream.seek(1L << 32)
      }
      assert(stream.getPos == 1L)

      val buf = new Array[Byte](2)
      assert(stream.read(3L, buf, 0, 1) == -1)
      assert(stream.read(4L, buf, 0, 1) == -1)
      assert(stream.read(1L << 32, buf, 0, 1) == -1)
      assert(stream.getPos == 1L)

      intercept[IndexOutOfBoundsException] {
        stream.read(3L, new Array[Byte](1), 0, 2)
      }
      assert(stream.getPos == 1L)

      intercept[EOFException] {
        stream.read(-1L, buf, 0, 1)
      }
      assert(stream.getPos == 1L)
    }
  }

  test("seek to exact EOF and valid positioned read succeed") {
    withTestStream("abc") { stream =>
      stream.seek(3L)
      assert(stream.getPos == 3L)
      assert(stream.read() == -1)

      stream.seek(0L)
      assert(stream.getPos == 0L)
      val buf = new Array[Byte](2)
      val nread = stream.read(1L, buf, 0, 2)
      assert(nread == 2)
      assert(new String(buf, StandardCharsets.UTF_8) == "bc")
      assert(stream.getPos == 0L)
    }
  }
}
