p='src/main/java/com/dellivery/ndr/conversation/Engine.java';t=open(p,encoding='utf8').read()
a=t.index('        if (s.phase().equals("CONFIRMING")) {'); b=t.index('        if (OFF_TOPIC.matcher(t).find())')
t=t[:a]+'''        if (s.phase().equals("CONFIRMING")) {
            boolean objects = NEGATION.matcher(t).find();
            if (YES.matcher(t).find() && !objects && !changes(s, t)) {
                return new Turn(to(s, "RESOLVED", s.action(), s.data()), null, s.action());
            }
            // a "no" with nothing new: ask again. With new details, carry on below and re-confirm.
            if (objects && !changes(s, t)) {
                return new Turn(to(s, "COLLECTING", null, Map.of()), ask(s.reason(), s.lang()), null);
            }
        }
'''+t[b:]
a=t.index('    private static Turn redirect(State s)')
t=t[:a]+'''    /** True if the message asks for something different from what is waiting for a "yes". */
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

'''+t[a:]
t=t.replace('    private static final Pattern OFF_TOPIC','''    private static final Pattern NEGATION = p("\\\\b(no|not|nahi+n?|nhi|but|lekin|magar|galat|wrong)\\\\b|नहीं|लेकिन|गलत|இல்லை|ஆனால்|தவறு");
    private static final Pattern OFF_TOPIC''')
open(p,'w',encoding='utf8').write(t)

q='src/test/java/com/dellivery/ndr/conversation/EngineTest.java';u=open(q,encoding='utf8').read().rstrip()
u=u[:-1]+'''
    @Test
    void aNoIsNeverTreatedAsAYes() {
        for (String reply : new String[] {"ji nahi", "sahi nahi hai", "जी नहीं", "சரி இல்லை", "ok but make it morning"}) {
            assertNull(run("CUSTOMER_NOT_REACHABLE", "tomorrow evening", reply).write(), reply);
        }
    }
}
'''
open(q,'w',encoding='utf8').write(u)
print("Fix applied. Now run: mvn test")
