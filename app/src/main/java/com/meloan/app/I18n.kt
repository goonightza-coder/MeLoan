package com.meloan.app

/** ทุกข้อความที่ผู้ใช้เห็นต้องผ่านฟังก์ชันนี้ (ไทย / อังกฤษ) */
fun t(th: String, en: String): String = if (App.prefs.lang.value == "en") en else th
