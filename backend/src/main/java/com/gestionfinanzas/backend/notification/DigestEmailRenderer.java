package com.gestionfinanzas.backend.notification;

import com.gestionfinanzas.backend.summary.SummaryDtos;
import com.gestionfinanzas.backend.transaction.TransactionSource;
import com.gestionfinanzas.backend.transaction.TransactionType;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Genera el asunto, el HTML y el texto de los correos de avisos. */
@Component
public class DigestEmailRenderer {

    private static final Locale SPANISH = Locale.forLanguageTag("es-ES");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", SPANISH);
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("EEE d MMM", SPANISH);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", SPANISH);
    private static final String INCOME = "#4f7f2a";
    private static final String EXPENSE = "#8055bc";
    private static final String MUTED = "#80859a";
    private static final String WARNING = "#b23a52";

    private final String frontendUrl;

    public DigestEmailRenderer(@Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    public record Email(String subject, String html, String text) {
    }

    /** Resumen diario; incluye las alertas de pagos si las hay. */
    public Email summary(DailyDigest digest, String unsubscribeToken) {
        NumberFormat money = money();
        StringBuilder html = new StringBuilder();
        StringBuilder text = new StringBuilder();
        String greeting = "Buenos días, " + digest.userName();
        html.append(heading(greeting, capitalize(DAY.format(digest.today()))));
        text.append(greeting).append("\n").append(capitalize(DAY.format(digest.today()))).append("\n\n");

        if (!digest.alerts().isEmpty()) {
            appendAlerts(html, text, digest.alerts(), money);
        }

        DailyDigest.Day day = digest.yesterday();
        html.append(section("Ayer, " + DAY.format(day.date())));
        text.append("AYER\n");
        if (day.movementCount() == 0) {
            html.append(paragraph("No registraste movimientos."));
            text.append("No registraste movimientos.\n\n");
        } else {
            html.append(twoFigures("Ingresos", money.format(day.income()), INCOME,
                    "Gastos", money.format(day.expenses()), EXPENSE));
            text.append("Ingresos: ").append(money.format(day.income()))
                    .append(" · Gastos: ").append(money.format(day.expenses())).append("\n");
            html.append("<table role=\"presentation\" width=\"100%\" style=\"border-collapse:collapse;margin-top:8px\">");
            for (DailyDigest.Movement movement : day.topMovements()) {
                boolean income = movement.type() == TransactionType.INCOME;
                String amount = (income ? "+" : "-") + money.format(movement.amount());
                html.append(row(movement.description(),
                        movement.category() + " · " + sourceLabel(movement.source()),
                        amount, income ? INCOME : EXPENSE));
                text.append("  ").append(amount).append("  ").append(movement.description())
                        .append(" (").append(sourceLabel(movement.source())).append(")\n");
            }
            html.append("</table>");
            if (day.movementCount() > day.topMovements().size()) {
                int more = day.movementCount() - day.topMovements().size();
                html.append(paragraph("Y " + more + (more == 1 ? " movimiento más." : " movimientos más.")));
            }
            text.append("\n");
        }

        DailyDigest.Period month = digest.month();
        String monthTitle = (month.closing() ? "Cierre de " : "Este mes · ") + MONTH.format(month.from());
        html.append(section(monthTitle));
        html.append(threeFigures(month, money));
        text.append(monthTitle.toUpperCase(SPANISH)).append("\n")
                .append("Ingresos: ").append(money.format(month.income()))
                .append(" · Gastos: ").append(money.format(month.expenses()))
                .append(" · Balance: ").append(money.format(month.balance())).append("\n");
        if (!month.topExpenseCategories().isEmpty()) {
            html.append("<p style=\"margin:10px 0 0;color:").append(MUTED).append(";font-size:13px\">Donde más gastas: ");
            text.append("Donde más gastas: ");
            List<SummaryDtos.CategoryTotal> categories = month.topExpenseCategories();
            for (int index = 0; index < categories.size(); index++) {
                SummaryDtos.CategoryTotal category = categories.get(index);
                String separator = index == 0 ? "" : " · ";
                html.append(separator).append("<strong style=\"color:#24252d\">").append(escape(category.category()))
                        .append("</strong> ").append(money.format(category.total()));
                text.append(separator).append(category.category()).append(" ").append(money.format(category.total()));
            }
            html.append("</p>");
            text.append("\n");
        }
        text.append("\n");

        SummaryDtos.Balances balances = digest.balances();
        html.append(section("Tus saldos"));
        String bank = balances.bank() == null ? "Sin sincronizar" : money.format(balances.bank());
        html.append("<table role=\"presentation\" width=\"100%\" style=\"border-collapse:collapse\">")
                .append(row("Efectivo", "Según tus movimientos en efectivo", money.format(balances.cash()), "#24252d"))
                .append(row("Banco", balances.bank() == null ? "Vincula tu banco en la app" : "Última sincronización",
                        bank, "#24252d"))
                .append(row("Total", "", money.format(balances.total()), "#24252d"))
                .append("</table>");
        text.append("SALDOS\nEfectivo: ").append(money.format(balances.cash()))
                .append(" · Banco: ").append(bank)
                .append(" · Total: ").append(money.format(balances.total())).append("\n\n");

        html.append(section("Pagos próximos"));
        text.append("PAGOS PRÓXIMOS\n");
        if (digest.overduePayments().isEmpty() && digest.upcomingPayments().isEmpty()) {
            html.append(paragraph("Nada vence en los próximos " + DailyDigestBuilder.UPCOMING_DAYS + " días."));
            text.append("Nada vence en los próximos ").append(DailyDigestBuilder.UPCOMING_DAYS).append(" días.\n");
        } else {
            html.append("<table role=\"presentation\" width=\"100%\" style=\"border-collapse:collapse\">");
            for (DailyDigest.PaymentItem payment : digest.overduePayments()) {
                html.append(row(payment.name(), "Vencido el " + SHORT_DAY.format(payment.date()),
                        money.format(payment.amount()), WARNING));
                text.append("  VENCIDO ").append(payment.name()).append(" ").append(money.format(payment.amount())).append("\n");
            }
            for (DailyDigest.PaymentItem payment : digest.upcomingPayments()) {
                html.append(row(payment.name(), capitalize(SHORT_DAY.format(payment.date())) + " · " + payment.category(),
                        money.format(payment.amount()), "#24252d"));
                text.append("  ").append(SHORT_DAY.format(payment.date())).append(" ").append(payment.name())
                        .append(" ").append(money.format(payment.amount())).append("\n");
            }
            html.append("</table>");
            BigDecimal total = digest.total(digest.overduePayments()).add(digest.total(digest.upcomingPayments()));
            html.append(paragraph("Total a pagar: <strong style=\"color:#24252d\">" + money.format(total) + "</strong>"));
            text.append("Total a pagar: ").append(money.format(total)).append("\n");
        }

        html.append(footer(unsubscribeToken, "SUMMARY", "el resumen diario"));
        text.append(textFooter(unsubscribeToken, "SUMMARY"));
        String subject = "Tu resumen del " + SHORT_DAY.format(digest.today())
                + (digest.alerts().isEmpty() ? "" : " · " + alertCount(digest.alerts()));
        return new Email(subject, wrap(html.toString()), text.toString());
    }

    /** Correo solo con alertas, para quien no tiene activado el resumen. */
    public Email alerts(String userName, List<DailyDigest.PaymentAlert> alerts, String unsubscribeToken) {
        NumberFormat money = money();
        StringBuilder html = new StringBuilder(heading("Hola, " + userName, "Tienes pagos que vencen pronto"));
        StringBuilder text = new StringBuilder("Hola, " + userName + "\n\n");
        appendAlerts(html, text, alerts, money);
        html.append(footer(unsubscribeToken, "ALERTS", "las alertas de pagos"));
        text.append(textFooter(unsubscribeToken, "ALERTS"));
        String subject = alerts.size() == 1
                ? alertTitle(alerts.getFirst()) + ": " + alerts.getFirst().payment().name()
                : alertCount(alerts);
        return new Email(subject, wrap(html.toString()), text.toString());
    }

    private void appendAlerts(StringBuilder html, StringBuilder text, List<DailyDigest.PaymentAlert> alerts,
                              NumberFormat money) {
        html.append("<div style=\"background:#fff4f6;border-radius:10px;padding:14px 16px;margin:18px 0 4px\">")
                .append("<p style=\"margin:0 0 8px;font-weight:700;color:").append(WARNING).append("\">Atención</p>")
                .append("<table role=\"presentation\" width=\"100%\" style=\"border-collapse:collapse\">");
        text.append("ATENCIÓN\n");
        for (DailyDigest.PaymentAlert alert : alerts) {
            DailyDigest.PaymentItem payment = alert.payment();
            String detail = alertTitle(alert) + " · " + capitalize(SHORT_DAY.format(payment.date()));
            html.append(row(payment.name(), detail, money.format(payment.amount()), WARNING));
            text.append("  ").append(detail).append(": ").append(payment.name()).append(" ")
                    .append(money.format(payment.amount())).append("\n");
        }
        html.append("</table></div>");
        text.append("\n");
    }

    private static String alertTitle(DailyDigest.PaymentAlert alert) {
        return switch (alert.kind()) {
            case DUE_TODAY -> "Vence hoy";
            case OVERDUE -> "Venció ayer";
            case DUE_SOON -> alert.daysUntil() == 1 ? "Vence mañana" : "Vence en " + alert.daysUntil() + " días";
        };
    }

    private static String alertCount(List<DailyDigest.PaymentAlert> alerts) {
        return alerts.size() == 1 ? "1 pago requiere tu atención" : alerts.size() + " pagos requieren tu atención";
    }

    private String footer(String token, String type, String what) {
        String settings = escape(frontendUrl + "/");
        String unsubscribe = escape(frontendUrl + "/#unsubscribe=" + token + "&type=" + type);
        return "<p style=\"margin:28px 0 0;padding-top:16px;border-top:1px solid #eceef3;color:" + MUTED
                + ";font-size:12px;line-height:1.6\">Recibes este correo porque lo activaste en Ajustes. "
                + "<a href=\"" + settings + "\" style=\"color:" + EXPENSE + "\">Abrir la app</a> · "
                + "<a href=\"" + unsubscribe + "\" style=\"color:" + MUTED + "\">Dejar de recibir " + what + "</a></p>";
    }

    private String textFooter(String token, String type) {
        return "\n--\nAbrir la app: " + frontendUrl + "/\nDarse de baja: " + frontendUrl
                + "/#unsubscribe=" + token + "&type=" + type + "\n";
    }

    private static String heading(String title, String subtitle) {
        return "<p style=\"margin:0;font-size:20px;font-weight:700;color:#24252d\">" + escape(title) + "</p>"
                + "<p style=\"margin:4px 0 0;color:" + MUTED + ";font-size:13px\">" + escape(subtitle) + "</p>";
    }

    private static String section(String title) {
        return "<p style=\"margin:26px 0 10px;font-size:12px;font-weight:700;letter-spacing:.5px;"
                + "text-transform:uppercase;color:" + MUTED + "\">" + escape(title) + "</p>";
    }

    private static String paragraph(String safeHtml) {
        return "<p style=\"margin:8px 0 0;color:" + MUTED + ";font-size:13px\">" + safeHtml + "</p>";
    }

    private static String row(String title, String subtitle, String amount, String color) {
        return "<tr><td style=\"padding:8px 0;border-bottom:1px solid #f1f2f5\">"
                + "<div style=\"font-size:14px;color:#24252d\">" + escape(title) + "</div>"
                + (subtitle.isEmpty() ? "" : "<div style=\"font-size:12px;color:" + MUTED + "\">" + escape(subtitle) + "</div>")
                + "</td><td align=\"right\" style=\"padding:8px 0;border-bottom:1px solid #f1f2f5;font-size:14px;"
                + "font-weight:700;white-space:nowrap;color:" + color + "\">" + escape(amount) + "</td></tr>";
    }

    private static String twoFigures(String leftLabel, String left, String leftColor,
                                     String rightLabel, String right, String rightColor) {
        return "<table role=\"presentation\" width=\"100%\" style=\"border-collapse:collapse\"><tr>"
                + figure(leftLabel, left, leftColor) + figure(rightLabel, right, rightColor) + "</tr></table>";
    }

    private static String threeFigures(DailyDigest.Period month, NumberFormat money) {
        return "<table role=\"presentation\" width=\"100%\" style=\"border-collapse:collapse\"><tr>"
                + figure("Ingresos", money.format(month.income()), INCOME)
                + figure("Gastos", money.format(month.expenses()), EXPENSE)
                + figure("Balance", money.format(month.balance()), "#24252d") + "</tr></table>";
    }

    private static String figure(String label, String value, String color) {
        return "<td style=\"padding:4px 12px 4px 0\"><div style=\"font-size:12px;color:" + MUTED + "\">" + escape(label)
                + "</div><div style=\"font-size:18px;font-weight:700;color:" + color + "\">" + escape(value) + "</div></td>";
    }

    private static String wrap(String body) {
        return "<!DOCTYPE html><html lang=\"es\"><body style=\"margin:0;background:#f6f7fb;"
                + "font-family:Arial,Helvetica,sans-serif\"><table role=\"presentation\" width=\"100%\" "
                + "style=\"border-collapse:collapse\"><tr><td align=\"center\" style=\"padding:24px 12px\">"
                + "<table role=\"presentation\" width=\"100%\" style=\"max-width:560px;border-collapse:collapse;"
                + "background:#ffffff;border-radius:12px\"><tr><td style=\"padding:28px\">"
                + "<p style=\"margin:0 0 18px;font-weight:700;color:" + EXPENSE + "\">+ números</p>"
                + body + "</td></tr></table></td></tr></table></body></html>";
    }

    private static String sourceLabel(TransactionSource source) {
        return source == TransactionSource.BANK ? "Banco" : "Efectivo";
    }

    private static NumberFormat money() {
        return NumberFormat.getCurrencyInstance(SPANISH);
    }

    private static String capitalize(String value) {
        return value.isEmpty() ? value : value.substring(0, 1).toUpperCase(SPANISH) + value.substring(1);
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value, "UTF-8");
    }
}
