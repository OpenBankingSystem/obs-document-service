package ua.obs.document.application;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.stereotype.Component;
import ua.obs.document.domain.DocumentProblem;
import ua.obs.document.domain.GenerateDocument;
import ua.obs.document.domain.LoanType;

/** Templates are selected by a trusted versioned registry, never supplied as HTML. */
@Component
public class LoanTemplateRegistry {
    private static final Map<LoanType, Template> TEMPLATES = Map.of(
            LoanType.TERM_LOAN, new Template("TERM_LOAN_APPLICATION", "Заява на строковий кредит",
                    "Прошу розглянути надання строкового кредиту на зазначених нижче умовах. Погашення здійснюється згідно з погодженим графіком платежів."),
            LoanType.CREDIT_LINE, new Template("CREDIT_LINE_APPLICATION", "Заява на кредитну лінію",
                    "Прошу розглянути відкриття кредитної лінії з наведеним лімітом та строком. Вибірки коштів і погашення регулюються умовами погодженого кредитного договору."),
            LoanType.OVERDRAFT, new Template("OVERDRAFT_APPLICATION", "Заява на овердрафт",
                    "Прошу розглянути встановлення ліміту овердрафту до поточного рахунку. Рахунок обслуговується сервісом рахунків; умови користування лімітом наведені нижче."));

    public byte[] render(GenerateDocument command) {
        Template template = TEMPLATES.get(command.loanType());
        if (!template.code().equals(command.templateCode()) || command.templateVersion() != 1)
            throw new DocumentProblem(422, "UNSUPPORTED_LOAN_TEMPLATE");
        var html = new StringBuilder("<!doctype html>\n<html lang=\"uk\"><head><meta charset=\"UTF-8\"><title>")
                .append(escape(template.title())).append("</title></head><body>\n<h1>")
                .append(escape(template.title())).append("</h1>\n<p>").append(escape(template.text())).append("</p>\n<dl>\n");
        term(html, "Клієнт", command.clientId().toString());
        term(html, "Заявка", command.applicationId().toString());
        term(html, "Редакція заявки", Long.toString(command.applicationRevision()));
        term(html, "Заявник", command.applicantUserId().toString());
        term(html, "Тип кредиту", command.loanType().name());
        term(html, "Шаблон", command.templateCode());
        term(html, "Версія шаблону", Integer.toString(command.templateVersion()));
        command.data().forEach((key, value) -> term(html, key, value));
        html.append("</dl>\n<p>Ця заява підлягає розгляду банком. Остаточні умови визначаються погодженим кредитним договором.</p>\n</body></html>\n");
        return html.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void term(StringBuilder target, String label, String value) {
        target.append("<dt>").append(escape(label)).append("</dt><dd>").append(escape(value)).append("</dd>\n");
    }
    static String escape(String input) {
        return input.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
    private record Template(String code, String title, String text) {}
}
