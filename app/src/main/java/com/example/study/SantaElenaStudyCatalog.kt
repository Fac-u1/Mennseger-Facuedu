package com.example.study

import com.example.auth.PhoneNumberFormatter
import com.example.i18n.AppLanguage

enum class SantaElenaCampus(
    val wireId: String,
    val labelEs: String,
    val labelEn: String,
    val shortLabelEs: String,
    val shortLabelEn: String,
    val addressEs: String,
    val addressEn: String,
    val mapsUrl: String
) {
    MONTEVIDEO_MALVIN(
        wireId = "montevideo_malvin",
        labelEs = "Sede Montevideo (Malvín)",
        labelEn = "Montevideo Campus (Malvín)",
        shortLabelEs = "Montevideo · Malvín",
        shortLabelEn = "Montevideo · Malvín",
        addressEs = "Avda. Gral. Rivera 4212 · Inicial 4327",
        addressEn = "Avda. Gral. Rivera 4212 · Early Years 4327",
        mapsUrl = "https://www.google.com/maps/search/?api=1&query=Colegio+Santa+Elena+Montevideo+Malvin+Avda+Gral+Rivera+4212"
    ),
    LAGOMAR(
        wireId = "lagomar",
        labelEs = "Sede Lagomar (Ciudad de la Costa)",
        labelEn = "Lagomar Campus (Ciudad de la Costa)",
        shortLabelEs = "Lagomar · Ciudad de la Costa",
        shortLabelEn = "Lagomar · Ciudad de la Costa",
        addressEs = "Rambla Costanera Km 21 y 1/2",
        addressEn = "Rambla Costanera Km 21.5",
        mapsUrl = "https://www.google.com/maps/search/?api=1&query=Colegio+Santa+Elena+Lagomar+Rambla+Costanera+Km+21"
    );

    fun label(language: AppLanguage): String =
        if (language == AppLanguage.EN) labelEn else labelEs

    fun shortLabel(language: AppLanguage): String =
        if (language == AppLanguage.EN) shortLabelEn else shortLabelEs

    fun address(language: AppLanguage): String =
        if (language == AppLanguage.EN) addressEn else addressEs

    companion object {
        fun fromWireId(raw: String?): SantaElenaCampus? {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireId == clean }
        }
    }
}

data class SantaElenaTeacher(
    val uid: String,
    val phoneNumber: String,
    val name: String,
    val subjectEs: String,
    val subjectEn: String,
    val campus: SantaElenaCampus,
    val welcomeEs: String,
    val welcomeEn: String
) {
    fun subject(language: AppLanguage): String =
        if (language == AppLanguage.EN) subjectEn else subjectEs

    fun welcomeMessage(studentName: String, language: AppLanguage): String =
        if (language == AppLanguage.EN) {
            welcomeEn.replace("{name}", studentName)
        } else {
            welcomeEs.replace("{name}", studentName)
        }

    fun chatTitle(language: AppLanguage): String =
        "$name · ${subject(language)}"
}

object SantaElenaStudyCatalog {
    val allTeachers: List<SantaElenaTeacher> = listOf(
        // Sede Montevideo (Malvín)
        SantaElenaTeacher(
            uid = "teacher_mvd_valeria",
            phoneNumber = "098 214 101",
            name = "Maestra Valeria",
            subjectEs = "Lengua y Literatura",
            subjectEn = "Language & Literature",
            campus = SantaElenaCampus.MONTEVIDEO_MALVIN,
            welcomeEs = "¡Hola {name}! Soy tu Maestra Valeria de Lengua (Sede Montevideo · Malvín). Escribime por acá si tenés dudas con lecturas, redacción o tareas.",
            welcomeEn = "Hi {name}! I'm Ms. Valeria, your Language teacher (Montevideo · Malvín Campus). Message me here with reading, writing, or homework questions."
        ),
        SantaElenaTeacher(
            uid = "teacher_mvd_sofia",
            phoneNumber = "098 214 102",
            name = "Maestra Sofía",
            subjectEs = "Matemática y Ciencias",
            subjectEn = "Math & Science",
            campus = SantaElenaCampus.MONTEVIDEO_MALVIN,
            welcomeEs = "¡Hola {name}! Soy la Maestra Sofía de Matemática y Ciencias (Sede Montevideo · Malvín). ¿En qué ejercicio o tema te puedo ayudar hoy?",
            welcomeEn = "Hello {name}! I'm Ms. Sofía, Math & Science (Montevideo · Malvín Campus). Which problem or topic can I help you with today?"
        ),
        SantaElenaTeacher(
            uid = "teacher_mvd_camila",
            phoneNumber = "098 214 103",
            name = "Teacher Camila",
            subjectEs = "Inglés (English)",
            subjectEn = "English",
            campus = SantaElenaCampus.MONTEVIDEO_MALVIN,
            welcomeEs = "Hi {name}! Soy Teacher Camila de Inglés en Santa Elena Montevideo. Practiquemos vocabulario, gramática o pronunciación cuando quieras.",
            welcomeEn = "Hi {name}! I'm Teacher Camila for English at Santa Elena Montevideo. Let's practice vocabulary, grammar, or speaking anytime."
        ),
        SantaElenaTeacher(
            uid = "teacher_mvd_lucia",
            phoneNumber = "098 214 104",
            name = "Maestra Lucía",
            subjectEs = "Historia y Geografía",
            subjectEn = "History & Geography",
            campus = SantaElenaCampus.MONTEVIDEO_MALVIN,
            welcomeEs = "¡Bienvenido/a {name}! Soy la Maestra Lucía de Historia y Geografía (Montevideo · Malvín). Mandame tus consultas del proyecto o clase.",
            welcomeEn = "Welcome {name}! I'm Ms. Lucía for History & Geography (Montevideo · Malvín). Send me your class or project questions anytime."
        ),

        // Sede Lagomar (Ciudad de la Costa)
        SantaElenaTeacher(
            uid = "teacher_lag_carolina",
            phoneNumber = "098 315 201",
            name = "Maestra Carolina",
            subjectEs = "Lengua y Comunicación",
            subjectEn = "Language & Communication",
            campus = SantaElenaCampus.LAGOMAR,
            welcomeEs = "¡Hola {name}! Soy tu Maestra Carolina en Sede Lagomar (Ciudad de la Costa). Consultame por tareas, lecturas o entregas cuando necesites.",
            welcomeEn = "Hi {name}! I'm Ms. Carolina at Lagomar Campus (Ciudad de la Costa). Ask me about readings, assignments, or class notes anytime."
        ),
        SantaElenaTeacher(
            uid = "teacher_lag_mariana",
            phoneNumber = "098 315 202",
            name = "Maestra Mariana",
            subjectEs = "Matemática y Ciencias",
            subjectEn = "Math & Science",
            campus = SantaElenaCampus.LAGOMAR,
            welcomeEs = "¡Hola {name}! Soy la Maestra Mariana de Matemática y Ciencias (Sede Lagomar). Pasame la cuenta o experimento y lo repasamos juntos.",
            welcomeEn = "Hi {name}! I'm Ms. Mariana for Math & Science (Lagomar Campus). Send me the exercise or lab question and we'll solve it together."
        ),
        SantaElenaTeacher(
            uid = "teacher_lag_natalia",
            phoneNumber = "098 315 203",
            name = "Teacher Natalia",
            subjectEs = "Inglés (English)",
            subjectEn = "English",
            campus = SantaElenaCampus.LAGOMAR,
            welcomeEs = "Hello {name}! Soy Teacher Natalia de Inglés en Santa Elena Lagomar. Podés escribirme en español o inglés para practicar.",
            welcomeEn = "Hello {name}! I'm Teacher Natalia for English at Santa Elena Lagomar. Feel free to write in Spanish or English to practice."
        ),
        SantaElenaTeacher(
            uid = "teacher_lag_fernanda",
            phoneNumber = "098 315 204",
            name = "Maestra Fernanda",
            subjectEs = "Ciencias Sociales y Proyecto",
            subjectEn = "Social Studies & Projects",
            campus = SantaElenaCampus.LAGOMAR,
            welcomeEs = "¡Hola {name}! Soy la Maestra Fernanda en Sede Lagomar. Estoy acá para ayudarte con resúmenes, mapas y trabajos de clase.",
            welcomeEn = "Hi {name}! I'm Ms. Fernanda at Lagomar Campus. I'm here to help you with summaries, maps, and class projects."
        )
    )

    fun teachersForCampus(campus: SantaElenaCampus): List<SantaElenaTeacher> =
        allTeachers.filter { it.campus == campus }

    fun findTeacherByInput(rawInput: String): SantaElenaTeacher? {
        val clean = rawInput.trim()
        if (clean.isBlank()) return null
        val targetDigits = PhoneNumberFormatter.digitsOnly(
            PhoneNumberFormatter.normalizeShortNumberOrNull(clean) ?: clean
        )
        return allTeachers.firstOrNull { teacher ->
            teacher.uid.equals(clean, ignoreCase = true) ||
                (targetDigits.length == 9 && PhoneNumberFormatter.digitsOnly(teacher.phoneNumber) == targetDigits)
        }
    }

    fun findTeacherForChat(peerName: String, memberUids: List<String>): SantaElenaTeacher? {
        allTeachers.firstOrNull { t -> memberUids.contains(t.uid) }?.let { return it }
        return allTeachers.firstOrNull { t -> peerName.contains(t.name, ignoreCase = true) }
    }

    fun buildOfflineTeacherReply(
        teacher: SantaElenaTeacher,
        studentName: String,
        studentMessage: String,
        language: AppLanguage
    ): String {
        val cleanMsg = studentMessage.trim()
        return if (language == AppLanguage.EN) {
            "Got it, $studentName! As your ${teacher.subjectEn} teacher at ${teacher.campus.shortLabelEn}, I reviewed your note: \"${cleanMsg.take(80)}\". Break it into clear steps first, check your Santa Elena notebook examples, and send me your draft whenever you're ready!"
        } else {
            "¡Recibido, $studentName! Como tu ${teacher.name} de ${teacher.subjectEs} (${teacher.campus.shortLabelEs}), ya vi tu consulta: \"${cleanMsg.take(80)}\". Te sugiero anotar los datos clave primero, repasar el ejemplo del cuaderno y mandarme tu avance si querés que lo revisemos."
        }
    }
}
