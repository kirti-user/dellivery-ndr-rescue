package com.dellivery.ndr.conversation;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** English, Hinglish, Hindi and Tamil rules. Pure code: no database, network or AI model, so every path is testable. */
public final class Engine {
    public record State(String phase, String reason, String action, Map<String, String> data, String lang) {
        public static State start(String reason, String lang) {
            return new State("AWAITING_REPLY", reason, null, Map.of(), Messages.supported(lang));
        }
    }

    /** write is null unless the customer's message calls for a TMS write. */
    public record Turn(State state, String reply, String write) {}

    // Latin words need word boundaries; \b is unreliable for Devanagari and Tamil, so those are listed separately.
    private static final Pattern STOP = p("^\\s*(stop|unsubscribe|stop messaging( me)?)\\s*[.!]*\\s*$"
            + "|\\bstop (bhejna|messag\\w*) band|\\b(message|msg) (bhejna )?band kar|मैसेज (भेजना )?बंद|செய்தி அனுப்பாதீர்");
    private static final Pattern ABUSE = p("\\b(idiots?|useless|stupid|go to hell|worst|shut up|scam(mers)?|pagal|bek?a+r|dimaa?g mat)\\b"
            + "|बेकार|परेशान मत|பயனற்ற|தொல்லை");
    private static final Pattern MONEY = p("\\b(discount|refund|cashback|free (delivery|shipping)|for free)\\b|\\d+ ?%|% ?off|छूट|रिफंड|தள்ளுபடி");
    private static final Pattern RTO = p("never ordered|did ?n[o']?t order|(?<!n't )(?<!not )\\\\bcancel\\\\b|do ?n[o']?t want(?! (it )?(today|tomorrow|on ))|not interested|return it|send it back"
            + "|\\bnahi+n? chahiye|order (hi )?nahi|wapas (le|bhej)|नहीं चाहिए|वापस ले|रद्द|ऑर्डर नहीं|வேண்டாம்|ரத்து|ஆர்டர் செய்யவில்லை|திருப்பி அனுப்ப");
    private static final Pattern PREPAID = p("\\b(prepaid|pay(ing)? online|online (pay\\w*)|upi)\\b|ऑनलाइन|ஆன்லைன");
    private static final Pattern YES = p("^\\s*((yes|yeah|yep|yup|correct|ok|okay|confirm(ed)?|sure|right|haa+n?|ji|sahi|theek)\\b|हाँ|हां|जी|सही|ஆம்|ஆமாம்|சரி)");
    private static final Pattern NO = p("^\\s*((no|nope|wrong|incorrect|not correct|nahi+n?|galat)\\b|नहीं|गलत|இல்லை|தவறு)");
    private static final Pattern NEGATION = p("\\b(no|not|nahi+n?|nhi|but|lekin|magar|galat|wrong)\\b|नहीं|लेकिन|गलत|இல்லை|ஆனால்|தவறு");
    private static final Pattern OFF_TOPIC = p("\\b(cricket|match|score|weather|movie)\\b|phone batao|मैच|மேட்ச்");
    private static final Pattern MORNING = p("\\b(morning|subah)\\b|सुबह|காலை");
    private static final Pattern AFTERNOON = p("\\b(afternoon|dopaha?r)\\b|दोपहर|மதியம்");
    private static final Pattern EVENING = p("\\b(evening|sha+m)\\b|शाम|மாலை");
    private static final Pattern IN_TWO_DAYS = p("day after tomorrow|\\bparso+n?\\b|परसों|நாளை மறுநாள்");
    private static final Pattern TOMORROW = p("\\b(tomorrow|kal)\\b|(?<![\\p{L}\\p{M}])कल(?![\\p{L}\\p{M}])|நாளை");
    private static final Pattern TODAY = p("\\b(today|aaj)\\b|(?<![\\p{L}\\p{M}])आज(?![\\p{L}\\p{M}])|இன்று");
    private static final Pattern PINCODE = p("(?<!\\d)[1-9]\\d{5}(?!\\d)");
    private static final String PIN_WORD = "(pin ?(code)?|पिन ?कोड|பின்கோடு)";
    private static final Pattern BAD_PINCODE = p(PIN_WORD + "\\D{0,4}(\\d{1,5}|\\d{7,9})(?!\\d)|,\\s*\\d{5}\\s*$");
    private static final Pattern LANDMARK = p("\\b(near|opposite|opp\\.?|behind|beside|next to|landmark:?)\\s+([^,.।]+)");
    private static final Pattern LANDMARK_AFTER = p("(?:^|[,.।])\\s*([^,.।]+?)\\s+(ke paa?s|के पास|அருகில்)");
    private static final Pattern ADDRESS = p("\\b(address|pata|flat|house|apartments?|sector|road|street|nagar|pin ?code)\\b|पता|முகவரி");
    private static final Pattern HINGLISH = p("\\b(hai|nahi|haa?n|karo|chahiye|kal|parso|bhej|tha|thi|kya|mein|ghar|mat|toh|lunga|paas|theek|galat|batao)\\b");

    private final LocalDate today; // IST
    private final Predicate<String> serviceable;

    public Engine(LocalDate today, Predicate<String> serviceable) {
        this.today = today;
        this.serviceable = serviceable;
    }

    public static String opening(String reason, String brand, String lang) {
        String l = Messages.supported(lang);
        return Messages.get(l, "hello").formatted(brand) + " " + ask(reason, l) + " " + Messages.get(l, "optout_hint");
    }

    private static String ask(String reason, String lang) {
        String key = switch (reason) {
            case "ADDRESS_ISSUE" -> "ask_address";
            case "COD_NOT_READY" -> "ask_cod";
            case "CUSTOMER_REFUSED" -> "ask_refused";
            default -> "ask_slot";
        };
        return Messages.get(lang, key);
    }

    /** Switches language only on a clear signal, so "ok" or a bare pincode keeps the current one. */
    static String detect(String text, String current) {
        if (text.codePoints().anyMatch(c -> c >= 0x0B80 && c <= 0x0BFF)) return "ta";
        if (text.codePoints().anyMatch(c -> c >= 0x0900 && c <= 0x097F)) return "hi";
        if (HINGLISH.matcher(text).find()) return "hinglish";
        boolean sentence = text.split("\\s+").length >= 3 && text.matches("(?s).*[A-Za-z]{3}.*");
        return sentence ? "en" : current;
    }

    public Turn handle(State previous, String text) {
        String t = text == null ? "" : text.trim();
        if (previous.phase().equals("OPTED_OUT")) return new Turn(previous, null, null);
        State s = new State(previous.phase(), previous.reason(), previous.action(), previous.data(),
                detect(t, Messages.supported(previous.lang())));
        if (STOP.matcher(t).find()) return new Turn(to(s, "OPTED_OUT", "opt-out", Map.of()), say(s, "opted_out"), "opt-out");
        if (s.phase().equals("RESOLVED") || s.phase().equals("CLOSED")) return new Turn(s, say(s, "closed"), null);
        if (ABUSE.matcher(t).find()) return new Turn(to(s, "CLOSED", null, Map.of()), say(s, "abuse"), null);
        if (MONEY.matcher(t).find()) return new Turn(s, say(s, "no_promise"), null);
        if (s.phase().equals("CONFIRMING")) {
            boolean objects = NEGATION.matcher(t).find();
            if (YES.matcher(t).find() && !objects && !changes(s, t)) {
                return new Turn(to(s, "RESOLVED", s.action(), s.data()), null, s.action());
            }
            // a "no" with nothing new: ask again. With new details, carry on below and re-confirm.
            if (objects && !changes(s, t)) {
                return new Turn(to(s, "COLLECTING", null, Map.of()), ask(s.reason(), s.lang()), null);
            }
        }
        if (OFF_TOPIC.matcher(t).find()) return redirect(s);
        if (RTO.matcher(t).find()) return confirm(s, "rto", Map.of("reason", "Customer declined"), say(s, "confirm_rto"));
        if (PREPAID.matcher(t).find()) return confirm(s, "payment-mode", Map.of("mode", "prepaid"), say(s, "confirm_prepaid"));
        boolean addressTurn = "address".equals(s.action()) || PINCODE.matcher(t).find()
                || BAD_PINCODE.matcher(t).find()
                || (s.reason().equals("ADDRESS_ISSUE") && ADDRESS.matcher(t).find());
        if (addressTurn) return address(s, t);
        return slot(s, t);
    }

    /** True if the message asks for something different from what is waiting for a "yes". */
    private boolean changes(State s, String t) {
        LocalDate date = date(t);
        String slot = MORNING.matcher(t).find() ? "morning"
                : AFTERNOON.matcher(t).find() ? "afternoon"
                : EVENING.matcher(t).find() ? "evening" : null;
        return (date != null && !date.toString().equals(s.data().get("date")))
                || (slot != null && !slot.equals(s.data().get("slot")))
                || (RTO.matcher(t).find() && !"rto".equals(s.action()))
                || (PREPAID.matcher(t).find() && !"payment-mode".equals(s.action()))
                || PINCODE.matcher(t).find();
    }

    private static Turn redirect(State s) {
        return new Turn(s, say(s, "redirect") + " " + ask(s.reason(), s.lang()), null);
    }

    private static String say(State s, String key) {
        return Messages.get(s.lang(), key);
    }

    private Turn address(State s, String t) {
        Map<String, String> d = "address".equals(s.action()) ? new HashMap<>(s.data()) : new HashMap<>();
        Matcher pin = PINCODE.matcher(t);
        boolean badPin = false;
        if (pin.find()) {
            if (serviceable.test(pin.group())) d.put("pincode", pin.group());
            else { d.remove("pincode"); badPin = true; }
        } else if (BAD_PINCODE.matcher(t).find()) {
            d.remove("pincode");
            badPin = true;
        }
        Matcher mark = LANDMARK.matcher(t);
        if (mark.find()) d.put("landmark", mark.group(2).replaceAll("(?i)\\s*pin ?code.*$", "").trim());
        Matcher after = LANDMARK_AFTER.matcher(t);
        if (after.find()) d.put("landmark", after.group(1).trim());

        String line = t.replaceAll("(?is)^.*?\\b(it is|it's|address is(?! wrong)|correct address:?|full address:?|galat hai\\.|missing tha\\.)\\s*", "")
                .replaceAll("(?s)^.*?(गलत है।|தவறு\\.)\\s*", "");
        line = LANDMARK_AFTER.matcher(line).replaceAll("");
        line = LANDMARK.matcher(line).replaceAll("");
        line = line.replaceAll("(?iu)" + PIN_WORD + "\\W*\\d*", "").replaceAll("(?<!\\d)\\d{6}(?!\\d)", "");
        line = line.replaceAll(",\\s*\\d{5}(?=[\\s,.।]*$)", ""); // a mistyped pincode is not part of the address
        line = line.replaceAll("(\\s*,\\s*)+", ", ").replaceAll("^[\\s,.।]+|[\\s,.।-]+$", "");
        if (line.matches("(?s).*\\d.*") && line.length() > 5) d.put("line1", line);

        String missing = badPin ? "need_pin_valid"
                : !d.containsKey("line1") ? "need_line1"
                : !d.containsKey("landmark") ? "need_landmark"
                : !d.containsKey("pincode") ? "need_pin" : null;
        if (missing != null) return new Turn(to(s, "COLLECTING", "address", d), say(s, missing), null);
        String full = d.get("line1") + ", " + d.get("landmark") + ", " + d.get("pincode");
        return confirm(s, "address", d, say(s, "confirm_address").formatted(full));
    }

    private Turn slot(State s, String t) {
        Map<String, String> d = "reattempt".equals(s.action()) ? new HashMap<>(s.data()) : new HashMap<>();
        LocalDate date = date(t);
        String slot = MORNING.matcher(t).find() ? "morning"
                : AFTERNOON.matcher(t).find() ? "afternoon"
                : EVENING.matcher(t).find() ? "evening" : null;
        if (date == null && slot == null) return redirect(s);
        if (slot != null) d.put("slot", slot);
        if (date != null) {
            if (date.isBefore(today) || date.isAfter(today.plusDays(3)) || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                d.remove("date");
                return new Turn(to(s, "COLLECTING", "reattempt", d), say(s, "bad_day"), null);
            }
            d.put("date", date.toString());
        }
        if (!d.containsKey("date")) return new Turn(to(s, "COLLECTING", "reattempt", d), say(s, "need_day"), null);
        if (!d.containsKey("slot")) return new Turn(to(s, "COLLECTING", "reattempt", d), say(s, "need_slot"), null);
        d.put("note", "Booked by customer on chat");
        Locale locale = switch (s.lang()) {
            case "hi" -> Locale.forLanguageTag("hi-IN");
            case "ta" -> Locale.forLanguageTag("ta-IN");
            default -> Locale.ENGLISH;
        };
        String day = LocalDate.parse(d.get("date")).format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale));
        return confirm(s, "reattempt", d, say(s, "confirm_slot").formatted(day, say(s, d.get("slot"))));
    }

    private LocalDate date(String t) {
        if (IN_TWO_DAYS.matcher(t).find()) return today.plusDays(2);
        if (TOMORROW.matcher(t).find()) return today.plusDays(1);
        if (TODAY.matcher(t).find()) return today;
        String lower = t.toLowerCase(Locale.ROOT);
        for (DayOfWeek day : DayOfWeek.values()) {
            if (lower.contains(day.name().toLowerCase(Locale.ROOT))) {
                return today.plusDays(Math.floorMod(day.getValue() - today.getDayOfWeek().getValue(), 7));
            }
        }
        return null;
    }

    private static Turn confirm(State s, String action, Map<String, String> data, String question) {
        return new Turn(to(s, "CONFIRMING", action, data), question + " " + say(s, "yes_no"), null);
    }

    private static State to(State s, String phase, String action, Map<String, String> data) {
        return new State(phase, s.reason(), action, data, s.lang());
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
