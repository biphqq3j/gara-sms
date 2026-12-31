package com.github.biphqq3j.gara_sms;

import java.io.StringWriter;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import com.github.biphqq3j.gara_sms.core.HistoryCsv;
import com.github.biphqq3j.gara_sms.core.Ledger;
import com.github.biphqq3j.gara_sms.core.Letter;
import com.github.biphqq3j.gara_sms.core.Plan;
import com.github.biphqq3j.gara_sms.core.Segments;
import com.github.biphqq3j.gara_sms.core.Tariff;

/** Offline JVM tests. No Android APIs, devices, phone permissions or networking. */
public final class Tests {
    static final String LOCAL = "09000000001", ABROAD = "+12025550100";
    static int checks;

    static void check(boolean result) {
        checks++;
        if (!result) throw new AssertionError("check " + checks);
    }

    public static void main(String[] args) throws Exception {
        numbers();
        segmentation();
        restrictedPhone();
        priceTables();
        routing();
        reports();
        month();
        csv();
        System.out.println("OK: " + checks + " checks");
    }

    static void numbers() {
        for (String s : Arrays.asList("０９０－００００－０００１", "+81 90-0000-0001", "010819000000001", LOCAL))
            check(LOCAL.equals(Plan.destination(s)));
        for (String s : Arrays.asList("0120", "+8109000000001", "0900000", "unknown", "", "090;00000001",
                "09000000001,08000000002", "0100", "+00000000001", "09000000001#"))
            check(Plan.destination(s) == null);
        check(Plan.destination(null) == null);
        check("01012025550100".equals(Plan.destination(ABROAD)));
        check(ABROAD.equals(Plan.key("01012025550100")));
        check("ABC-SMS".equals(Plan.key("ABC-SMS")));
        check(Plan.price("3.30") == 330 && Plan.price("0") == 0);
        check("33".equals(Plan.yen(3300)) && "0.01".equals(Plan.yen(1)));
        for (String s : Arrays.asList("-1", "3.321", "1e3", "1,", "100000")) {
            try { Plan.price(s); throw new AssertionError(); }
            catch (IllegalArgumentException expected) { checks++; }
        }
    }

    static String repeat(String s, int count) { return String.join("", Collections.nCopies(count, s)); }
    // Test double: approximate GSM basic/extended characters and UTF-16 capacity.
    static int count(String s) {
        int septets = s.length();
        for (char c : s.toCharArray()) {
            if (c > 127) return s.length() <= 70 ? 1 : (s.length() + 66) / 67;
            if (c == '^') septets++;
        }
        return septets <= 160 ? 1 : (septets + 152) / 153;
    }
    static void segmentation() {
        for (String unit : Arrays.asList("a", "電", "📮", "^")) {
            int max = unit.equals("a") ? 160 : unit.equals("^") ? 80 : unit.equals("電") ? 70 : 35;
            for (int n : new int[]{0, 1, max - 1, max, max + 1, max * 2, max * 2 + 1, max * 10}) {
                String text = repeat(unit, n);
                Plan p = new Plan(LOCAL, text, 330, 10000, Tests::count);
                check(p.parts.size() == (n + max - 1)/max);
                check(p.total() == 330 * p.parts.size());
                check(text.equals(String.join("", p.parts)));
                for (String part : p.parts) {
                    check(count(part) == 1);
                    check(!Character.isLowSurrogate(part.charAt(0)));
                    check(!Character.isHighSurrogate(part.charAt(part.length()-1)));
                }
            }
        }
        String mixed = repeat("電", 69) + "📮" + repeat("A", 170);
        Plan p = new Plan(ABROAD, mixed, 330, 10000, Tests::count);
        check(p.total() == 30000 && p.parts.get(1).startsWith("📮"));
        check(String.join("", p.parts).equals(mixed));
        p = new Plan(LOCAL, repeat("a",159) + "\r\n", 330, 10000, Tests::count);
        check(p.parts.get(1).equals("\r\n"));
        try { new Plan(LOCAL, "x", 0, 0, s -> 0); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    static List<String> divide(String body) {
        int max = body.charAt(0) == 'A' ? 153 : 67;
        List<String> list = new java.util.ArrayList<>();
        for (int from = 0; from < body.length(); from += max)
            list.add(body.substring(from, Math.min(body.length(), from + max)));
        return list;
    }
    static int measure(String text) {
        if (text.length() > 70) throw new AssertionError("Long restricted query");
        int cost = 0;
        for (char c : text.toCharArray()) {
            if (c > 127) return -1;
            cost += c == '^' ? 2 : 1;
        }
        return cost;
    }
    static void restrictedPhone() {
        for (String symbol : Arrays.asList("文", "a", "^", "📮")) {
            int single = symbol.equals("文") ? 70 : symbol.equals("a") ? 160 : symbol.equals("^") ? 80 : 35;
            int joined = symbol.equals("文") ? 67 : symbol.equals("a") ? 153 : symbol.equals("^") ? 76 : 33;
            for (int n : new int[]{0,1,single,single+1,2*joined,2*joined+1,10*joined,10*joined+1}) {
                String body = repeat(symbol,n);
                List<String> parts = Segments.divide(body,Tests::measure);
                check(parts.size() == (n == 0 ? 0 : n <= single ? 1 : (n+joined-1)/joined));
                check(String.join("",parts).equals(body));
                for (String s : parts) {
                    check(s.length() > 0 && !Character.isLowSurrogate(s.charAt(0))
                            && !Character.isHighSurrogate(s.charAt(s.length()-1)));
                }
            }
        }
        String mixed = repeat("a",138) + "文";
        List<String> parts = Segments.divide(mixed,Tests::measure);
        check(parts.size() == 3 && parts.get(0).length() == 67);
        parts = Segments.divide(repeat("a",152) + "^" + repeat("b",10),Tests::measure);
        check(parts.size() == 2 && parts.get(1).startsWith("^"));
    }
    static void priceTables() {
        check(Tariff.limit(0,false)==0 && Tariff.limit(0,true)==0);
        check(Tariff.limit(1,false)==70 && Tariff.limit(1,true)==160);
        check(Tariff.limit(2,false)==134 && Tariff.limit(2,true)==306);
        check(Tariff.limit(10,false)==670 && Tariff.limit(10,true)==1530);
        int[] totals = {330, 550, 605, 1120, 900, 0, 1500, 1531, 1631, 1650};
        Tariff local = new Tariff(totals), overseas = Tariff.linear(10000,10000);
        totals[0] = 100;
        check(local.price(1) == 330);
        for (int count=1; count<=Tariff.ROWS; count++) {
            int sum = 0;
            for (int i=0; i<count; i++) {
                check(local.part(count,i) >= 0);
                sum += local.part(count,i);
            }
            check(sum == local.price(count));
        }
        String body = repeat("文",135);
        Plan p = new Plan(LOCAL,body,local,overseas,Tests::count,Tests::divide);
        check(p.joined && p.total()==605 && p.separateCost()==660);
        check(p.fee(0)==330 && p.fee(1)==220 && p.fee(2)==55);
        p = new Plan(ABROAD,body,local,overseas,Tests::count,Tests::divide);
        check(!p.joined && p.total()==20000 && p.joinedCost()==30000);
        long now = System.currentTimeMillis();
        Letter old = message(now,LOCAL,body,Letter.SENT);
        Ledger month = new Ledger(now,Collections.singletonList(old),local,overseas,Tests::count);
        check(month.total()==605 && month.estimated==3);
    }
    static Plan automatic(String text, int extra) {
        return new Plan(LOCAL, text, 330, 10000, extra, 10000, Tests::count, Tests::divide);
    }
    static void routing() {
        check(!automatic(repeat("電",70),330).joined);
        for (int n : new int[]{71,134,141,201,670}) {
            Plan p = automatic(repeat("電",n),330);
            check(p.joined && p.joinedCost() == p.separateCost());
            check(String.join("",p.parts).equals(repeat("電",n)));
        }
        for (int n : new int[]{135,140}) {
            Plan p = automatic(repeat("電",n),330);
            check(!p.joined && p.parts.size() == 2);
            check(p.joinedCost() == 990 && p.total() == 660);
        }
        check(automatic(repeat("A",161),330).joined);
        check(automatic(repeat("A",306),330).joined);
        check(!automatic(repeat("A",307),330).joined);
        check(!automatic(repeat("電",671),330).joined);
        check(!automatic(repeat("電",71),400).joined);
        Plan discounted = automatic(repeat("電",135),100);
        check(discounted.joined && discounted.total() == 530);
        check(discounted.fee(0) == 330 && discounted.fee(1) == 100 && discounted.fee(2) == 100);
        Plan foreign = new Plan(ABROAD, repeat("A",307),330,10000,330,2500,Tests::count,Tests::divide);
        check(foreign.joined && foreign.total() == 15000);
        Plan bad = new Plan(LOCAL,repeat("電",71),330,10000,330,10000,Tests::count,
                body -> Arrays.asList("ab","cd"));
        check(!bad.joined && bad.joinedCount == 0);
        Plan unavailable = new Plan(LOCAL,repeat("電",71),330,10000,330,10000,Tests::count,
                body -> { throw new IllegalStateException(); });
        check(!unavailable.joined && unavailable.total() == 660);
        Plan surrogate = new Plan(LOCAL,repeat("📮",40),330,10000,330,10000,Tests::count,
                body -> Arrays.asList(body.substring(0,67),body.substring(67)));
        check(!surrogate.joined && surrogate.joinedCount == 0);
        long now = System.currentTimeMillis();
        Letter a = message(now,LOCAL,"a",Letter.SENT), b = message(now,LOCAL,"b",Letter.SENT);
        a.fee = 330; b.fee = 100;
        Letter old = message(now,LOCAL,repeat("電",135),Letter.SENT);
        Ledger bill = new Ledger(now,Arrays.asList(a,b,old),500,10000,250,10000,Tests::count);
        check(bill.total() == 1430 && bill.count() == 5 && bill.estimated == 3);
    }
    static void reports() {
        check(Letter.receipt(0,false) == Letter.DELIVERED);
        check(Letter.receipt(1,false) != Letter.DELIVERED);
        check(Letter.receipt(32,false) == Letter.WAITING);
        check(Letter.receipt(63,false) == Letter.WAITING);
        check(Letter.receipt(64,false) == Letter.UNDELIVERED);
        check(Letter.receipt(0,true) == Letter.WAITING);
        check(Letter.receipt(2 << 16,true) == Letter.DELIVERED);
        check(Letter.receipt(2 << 24,true) == Letter.WAITING);
        check(Letter.receipt(3 << 24,true) == Letter.UNDELIVERED);
        check(Letter.receipt(-1,false) == Letter.NONE);
    }
    static Letter message(long time, String address, String body, int type) {
        return new Letter(1, time, address, body, type, Letter.UNDELIVERED, false);
    }
    static void month() {
        Calendar c = Calendar.getInstance(Ledger.JAPAN);
        c.clear();
        c.set(2026, Calendar.DECEMBER, 1);
        long start = c.getTimeInMillis();
        c.add(Calendar.MONTH, 1);
        long end = c.getTimeInMillis();
        Letter fixed = message(start,LOCAL,"a",Letter.SENT);
        fixed.fee = 330;
        List<Letter> history = Arrays.asList(fixed, message(start - 1, LOCAL,"a",Letter.SENT),
            message(start, "123","b",Letter.SENT), message(end, LOCAL,"c",Letter.SENT),
            message(end-1,ABROAD,"d",Letter.SENT), message(start,LOCAL,repeat("字",71),Letter.SENT),
            message(start,LOCAL,"e",Letter.IN), message(start,LOCAL,"f",Letter.SENDING),
            message(start,LOCAL,"g",Letter.FAILED));
        Ledger ledger = new Ledger(start, history, 550, 10000, Tests::count);
        check(ledger.start == start && ledger.end == end);
        check(ledger.count() == 4 && ledger.domestic == 3 && ledger.overseas == 1);
        check(ledger.missing == 1 && ledger.estimated == 3);
        check(ledger.total() == 11430);
    }
    static void csv() throws Exception {
        StringWriter out = new StringWriter();
        List<Letter> rows = Arrays.asList(message(0, LOCAL, "電,文\"\n次行", Letter.IN),
                message(0,ABROAD,"=1+1",Letter.SENT),message(0,LOCAL,"omit",Letter.FAILED));
        String[] headings = {"日時","送受信の別","電話番号","本文"};
        HistoryCsv.write(out,rows,headings,"受信","送信",false);
        String s = out.toString();
        check(s.startsWith("\ufeff\"日時\",\"送受信の別\",\"電話番号\",\"本文\"\r\n"));
        check(s.contains("\"1970-01-01 09:00:00\",\"受信\",\"09000000001\",\"電,文\"\"\n次行\"\r\n"));
        check(!s.contains("omit") && s.contains("\"=1+1\""));
        out = new StringWriter();
        HistoryCsv.write(out,rows,headings,"受信","送信",true);
        check(out.toString().contains("\"'+12025550100\",\"'=1+1\""));
    }
}
