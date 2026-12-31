package com.github.biphqq3j.gara_sms.core;

import java.io.IOException;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class HistoryCsv {
    private HistoryCsv() {}

    public static void write(Writer out, List<Letter> messages, String[] headings,
                             String incoming, String outgoing, boolean safe) throws IOException {
        SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        date.setTimeZone(Ledger.JAPAN);
        out.write('\ufeff');
        row(out, headings);
        for (Letter msg : messages) {
            if (msg.type != Letter.IN && msg.type != Letter.SENT) continue;
            row(out, date.format(new Date(msg.time)), msg.incoming() ? incoming : outgoing,
                    safe ? protect(msg.address) : msg.address, safe ? protect(msg.body) : msg.body);
        }
    }

    private static String protect(String field) {
        String s = field.trim();
        return (!s.isEmpty() && "=+-@＝＋－＠".indexOf(s.charAt(0)) >= 0) ||
                field.startsWith("\t") || field.startsWith("\r") || field.startsWith("\n")
                ? "'" + field : field;
    }

    private static void row(Writer out, String... fields) throws IOException {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) out.write(',');
            out.write('"');
            out.write(fields[i].replace("\"", "\"\""));
            out.write('"');
        }
        out.write("\r\n");
    }
}
