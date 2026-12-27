package com.timewgui.domain.api

import kotlinx.serialization.SerializationException
import java.io.IOException
import java.net.ConnectException
import java.net.http.HttpTimeoutException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse

class AbsenceErrorTextTest {

    @Test
    fun `errors are explained in words`() {
        assertContains(absenceErrorText(AbsenceIoStatusException(401)), "key ID and secret")
        assertContains(absenceErrorText(AbsenceIoStatusException(500)), "500")
        assertContains(absenceErrorText(HttpTimeoutException("x")), "in time")
        assertContains(absenceErrorText(ConnectException()), "internet connection")
        assertContains(absenceErrorText(SerializationException("x")), "can\u2019t read")
    }

    @Test
    fun `credentials in a message are not repeated`() {
        listOf(IllegalArgumentException("invalid header value: Hawk mac=s3cr3t"), IOException("s3cr3t"), SerializationException("s3cr3t"))
            .forEach { assertFalse("s3cr3t" in absenceErrorText(it), it.toString()) }
    }
}
