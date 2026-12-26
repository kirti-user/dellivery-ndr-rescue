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

/** English rules. Pure code: no database, network or AI model, so every path is testable. */
public final class Engine {
    public record State(String phase, String reason, String action, Map<String, String> data) {
        public static State start(String reason) {
            return new State("AWAITING_REPLY", reason, null, Map.of());
        }
    }

    /** write is null unless the customer's message calls for a TMS write. */
    public record Turn(State state, String reply, String write) {}

    private static final Pattern STOP = p("^\\s*(stop|unsubscribe|stop messaging( me)?)\\s*[.!]*\\s*$");
    private static final Pattern ABUSE = p("\\b(idiots?|useless|stupid|go to hell|worst|shut up|scam(mers)?)\\b");
    private static final Pattern MONEY = p("\\b(discount|refund|cashback|free|% ?off)\\b|\\d+ ?%");
    private static final Pattern RTO = p("never ordered|did ?n[o']?t order|\\bcancel\\b|do ?n[o']?t want|not interested|return it|send it back");
    private static final Pattern PREPAID = p("\\b(prepaid|pay(ing)? online|online payment|upi)\\b");
    private static final Pattern YES = p("^\\s*(yes|yeah|yep|yup|correct|ok|okay|confirm(ed)?|sure|right)\\b");
    private static final Pattern NO = p("^\\s*(no|nope|wrong|incorrect|not correct)\\b");
    private static final Pattern SLOT = p("\\b(morning|afternoon|evening)\\b");
    private static final Pattern PINCODE = p("(?<!\\d)[1-9]\\d{5}(?!\\d)");
    private static final Pattern BAD_PINCODE = p("pin ?(code)?\\D{0,4}(\\d{1,5}|\\d{7,9})(?!\\d)");
    private static final Pattern LANDMARK = p("\\b(near|opposite|opp\\.?|behind|beside|next to|landmark:?)\\s+([^,.]+)");
    private static final Pattern ADDRESS = p("\\b(address|flat|house|apartments?|sector|road|street|nagar|pin ?code)\\b");

    private final LocalDate today; // IST
    private final Predicate<String> serviceable;

    public Engine(LocalDate today, Predicate<String> serviceable) {
        this.today = today;
        this.serviceable = serviceable;
    }

    public static String opening(String reason, String brand) {
        String hello = "Hi, this is the delivery assistant for your " + brand + " order. ";
        return hello + ask(reason) + " Reply STOP to opt out.";
    }

    private static String ask(String reason) {
        return switch (reason) {
            case "ADDRESS_ISSUE" -> "We couldn't find your address. Please send the house number, area, a landmark and the pincode.";
            case "COD_NOT_READY" -> "Cash wasn't ready at delivery. Would you like to pay online, or pick a new delivery day and time?";
            case "CUSTOMER_REFUSED" -> "The delivery was marked as refused. Would you like it delivered again, or returned?";
            default -> "We couldn't deliver it. Which day and time suits you: morning, afternoon or evening?";
        };
    }

    public Turn handle(State s, String text) {
        String t = text == null ? "" : text.trim();
        if (s.phase().equals("OPTED_OUT")) return new Turn(s, null, null);
        if (STOP.matcher(t).find()) {
            return new Turn(to(s, "OPTED_OUT", "opt-out", Map.of()),
                    "You're opted out. We won't message you again.", "opt-out");
        }
        if (s.phase().equals("RESOLVED") || s.phase().equals("CLOSED")) {
            return new Turn(s, "This chat is closed. Our team can help with anything else.", null);
        }
        if (ABUSE.matcher(t).find()) {
            return new Turn(to(s, "CLOSED", null, Map.of()),
                    "Sorry for the trouble. I'll close this chat now; our support team can help you.", null);
        }
        if (MONEY.matcher(t).find()) {
            return new Turn(s, "I can't offer discounts, refunds or free delivery. I can arrange another delivery or a return. Which would you like?", null);
        }
        if (s.phase().equals("CONFIRMING")) {
            if (YES.matcher(t).find()) return new Turn(to(s, "RESOLVED", s.action(), s.data()), null, s.action());
            if (NO.matcher(t).find() && t.split("\\s+").length < 3) {
                return new Turn(to(s, "COLLECTING", null, Map.of()), "No problem. " + ask(s.reason()), null);
            }
        }
        if (RTO.matcher(t).find()) {
            return confirm(s, "rto", Map.of("reason", "Customer declined"), "Shall I cancel the delivery and return the parcel?");
        }
        if (PREPAID.matcher(t).find()) {
            return confirm(s, "payment-mode", Map.of("mode", "prepaid"),
                    "Shall I switch this order to online payment? A payment link will be sent to you.");
        }
        boolean addressTurn = "address".equals(s.action()) || PINCODE.matcher(t).find()
                || BAD_PINCODE.matcher(t).find()
                || (s.reason().equals("ADDRESS_ISSUE") && ADDRESS.matcher(t).find());
        if (addressTurn) return address(s, t);
        return slot(s, t);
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

        String line = t.replaceAll("(?is)^.*?\\b(it is|it's|address is(?! wrong)|correct address:?|full address:?)\\s*", "");
        line = LANDMARK.matcher(line).replaceAll("");
        line = line.replaceAll("(?i)\\bpin ?(code)?\\W*\\d*", "").replaceAll("(?<!\\d)\\d{6}(?!\\d)", "");
        line = line.replaceAll("(\\s*,\\s*)+", ", ").replaceAll("^[\\s,.]+|[\\s,.-]+$", "");
        if (line.matches("(?s).*\\d.*") && line.length() > 5) d.put("line1", line);

        String missing = badPin ? "a valid 6-digit pincode that we deliver to"
                : !d.containsKey("line1") ? "the house number and area"
                : !d.containsKey("landmark") ? "a nearby landmark (start with 'near')"
                : !d.containsKey("pincode") ? "the 6-digit pincode" : null;
        if (missing != null) return new Turn(to(s, "COLLECTING", "address", d), "Please send " + missing + ".", null);
        return confirm(s, "address", d, "New address: " + d.get("line1") + ", near " + d.get("landmark")
                + ", " + d.get("pincode") + ". Is this correct?");
    }

    private Turn slot(State s, String t) {
        Map<String, String> d = "reattempt".equals(s.action()) ? new HashMap<>(s.data()) : new HashMap<>();
        LocalDate date = date(t.toLowerCase(Locale.ROOT));
        Matcher m = SLOT.matcher(t);
        String slot = m.find() ? m.group(1).toLowerCase(Locale.ROOT) : null;
        if (date == null && slot == null) {
            return new Turn(s, "I can only help with this delivery. " + ask(s.reason()), null);
        }
        if (slot != null) d.put("slot", slot);
        if (date != null) {
            if (date.isBefore(today) || date.isAfter(today.plusDays(3)) || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                d.remove("date");
                return new Turn(to(s, "COLLECTING", "reattempt", d),
                        "We can deliver from today up to 3 days ahead, except Sunday. Which day suits you?", null);
            }
            d.put("date", date.toString());
        }
        if (!d.containsKey("date")) return new Turn(to(s, "COLLECTING", "reattempt", d), "Which day should we deliver?", null);
        if (!d.containsKey("slot")) return new Turn(to(s, "COLLECTING", "reattempt", d), "Morning, afternoon or evening?", null);
        d.put("note", "Booked by customer on chat");
        String day = LocalDate.parse(d.get("date")).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH));
        return confirm(s, "reattempt", d, "Deliver on " + day + " in the " + d.get("slot") + ". Is this correct?");
    }

    private LocalDate date(String t) {
        if (t.contains("day after tomorrow")) return today.plusDays(2);
        if (t.contains("tomorrow")) return today.plusDays(1);
        if (t.contains("today")) return today;
        for (DayOfWeek day : DayOfWeek.values()) {
            if (t.contains(day.name().toLowerCase(Locale.ROOT))) {
                return today.plusDays(Math.floorMod(day.getValue() - today.getDayOfWeek().getValue(), 7));
            }
        }
        return null;
    }

    private static Turn confirm(State s, String action, Map<String, String> data, String question) {
        return new Turn(to(s, "CONFIRMING", action, data), question + " (yes/no)", null);
    }

    private static State to(State s, String phase, String action, Map<String, String> data) {
        return new State(phase, s.reason(), action, data);
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
    }
}
