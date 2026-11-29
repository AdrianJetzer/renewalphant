package ch.waechter.benachrichtigung

import ch.waechter.fachschicht.Empfaenger
import jakarta.mail.Authenticator
import jakarta.mail.Message
import jakarta.mail.PasswordAuthentication
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Properties

/** Die Zugangsdaten des Mailservers, aus der Umgebung (bei Brevo: smtp-relay.brevo.com, Port 587, STARTTLS). */
data class SmtpZugang(
    val host: String,
    val port: Int,
    val benutzer: String,
    val passwort: String,
    /** Die Absenderadresse, beim Mailserver als Absender bestätigt. */
    val absender: String,
) {
    override fun toString() = "SmtpZugang(host=$host, port=$port, benutzer=$benutzer, absender=$absender)" // ohne Passwort
}

/** Verschickt Benachrichtigungen als Text-E-Mail über SMTP mit STARTTLS. */
class EmailBenachrichtigungskanal(private val zugang: SmtpZugang) : Benachrichtigungskanal {
    private val session: Session = Session.getInstance(
        Properties().apply {
            put("mail.smtp.host", zugang.host)
            put("mail.smtp.port", zugang.port.toString())
            put("mail.smtp.auth", "true")
            put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.starttls.required", "true")
            put("mail.smtp.connectiontimeout", "10000")
            put("mail.smtp.timeout", "20000")
            put("mail.smtp.writetimeout", "20000")
        },
        object : Authenticator() {
            override fun getPasswordAuthentication() = PasswordAuthentication(zugang.benutzer, zugang.passwort)
        },
    )

    override suspend fun senden(benachrichtigung: Benachrichtigung, empfaenger: Empfaenger) {
        val adresse = requireNotNull(empfaenger.email) { "Es ist keine E-Mail-Adresse eingestellt." }
        val nachricht = MimeMessage(session).apply {
            setFrom(InternetAddress(zugang.absender, "Vertrags-Wächter", "UTF-8"))
            setRecipient(Message.RecipientType.TO, InternetAddress(adresse, true))
            setSubject(benachrichtigung.betreff, "UTF-8")
            setText(benachrichtigung.text, "UTF-8")
        }
        withContext(Dispatchers.IO) { Transport.send(nachricht) }
    }
}
