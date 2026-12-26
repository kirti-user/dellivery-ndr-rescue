package com.dellivery.ndr.conversation;

import java.util.Map;

/** Every customer-facing sentence. Fixed text, so the agent cannot invent a promise. */
public final class Messages {
    private static final Map<String, String[]> TEXT = Map.ofEntries(
            Map.entry("hello", new String[] {
                    "Hi, this is the delivery assistant for your %s order.",
                    "Namaste, aapke %s order ke delivery assistant se.",
                    "नमस्ते, आपके %s ऑर्डर के डिलीवरी असिस्टेंट की ओर से।",
                    "வணக்கம், உங்கள் %s ஆர்டரின் டெலிவரி உதவியாளர்."}),
            Map.entry("optout_hint", new String[] {
                    "Reply STOP to opt out.",
                    "Message band karne ke liye STOP likhein.",
                    "संदेश बंद करने के लिए STOP लिखें।",
                    "செய்திகளை நிறுத்த STOP என அனுப்பவும்."}),
            Map.entry("ask_slot", new String[] {
                    "We couldn't deliver it. Which day and time suits you: morning, afternoon or evening?",
                    "Delivery nahi ho payi. Kis din aur kab bhejein: subah, dopahar ya shaam?",
                    "डिलीवरी नहीं हो पाई। किस दिन और कब भेजें: सुबह, दोपहर या शाम?",
                    "டெலிவரி செய்ய முடியவில்லை. எந்த நாள், எப்போது அனுப்பலாம்: காலை, மதியம் அல்லது மாலை?"}),
            Map.entry("ask_address", new String[] {
                    "We couldn't find your address. Please send the house number, area, a landmark and the pincode.",
                    "Aapka address nahi mila. House number, area, landmark aur pincode bhejein.",
                    "आपका पता नहीं मिला। मकान नंबर, इलाका, लैंडमार्क और पिनकोड भेजें।",
                    "உங்கள் முகவரி கிடைக்கவில்லை. வீட்டு எண், பகுதி, அடையாள இடம், பின்கோடு அனுப்பவும்."}),
            Map.entry("ask_cod", new String[] {
                    "Cash wasn't ready at delivery. Would you like to pay online, or pick a new delivery day and time?",
                    "Delivery ke samay cash ready nahi tha. Online pay karenge, ya naya din aur time chunenge?",
                    "डिलीवरी के समय नकद तैयार नहीं था। ऑनलाइन भुगतान करेंगे, या नया दिन और समय चुनेंगे?",
                    "டெலிவரியின் போது பணம் தயாராக இல்லை. ஆன்லைனில் செலுத்துவீர்களா, அல்லது புதிய நாள், நேரம் தேர்வு செய்வீர்களா?"}),
            Map.entry("ask_refused", new String[] {
                    "The delivery was marked as refused. Would you like it delivered again, or returned?",
                    "Delivery refuse mark hui hai. Dobara bhejein, ya wapas kar dein?",
                    "डिलीवरी अस्वीकार दर्ज हुई है। दोबारा भेजें, या वापस कर दें?",
                    "டெலிவரி மறுக்கப்பட்டதாக பதிவாகியுள்ளது. மீண்டும் அனுப்பலாமா, அல்லது திருப்பி அனுப்பலாமா?"}),
            Map.entry("opted_out", new String[] {
                    "You're opted out. We won't message you again.",
                    "Aapko opt out kar diya hai. Ab koi message nahi aayega.",
                    "आपको सूची से हटा दिया गया है। अब कोई संदेश नहीं आएगा।",
                    "நீங்கள் விலக்கப்பட்டுள்ளீர்கள். இனி செய்தி அனுப்ப மாட்டோம்."}),
            Map.entry("closed", new String[] {
                    "This chat is closed. Our team can help with anything else.",
                    "Yeh chat band ho chuki hai. Aur madad ke liye hamari team se baat karein.",
                    "यह चैट बंद हो चुकी है। अन्य मदद के लिए हमारी टीम से संपर्क करें।",
                    "இந்த உரையாடல் முடிந்தது. மற்ற உதவிக்கு எங்கள் குழுவைத் தொடர்பு கொள்ளவும்."}),
            Map.entry("abuse", new String[] {
                    "Sorry for the trouble. I'll close this chat now; our support team can help you.",
                    "Pareshani ke liye maafi. Main chat band kar raha hoon; hamari support team madad karegi.",
                    "असुविधा के लिए क्षमा करें। मैं चैट बंद कर रहा हूँ; हमारी सहायता टीम मदद करेगी।",
                    "சிரமத்திற்கு வருந்துகிறோம். உரையாடலை முடிக்கிறேன்; எங்கள் உதவிக் குழு உதவும்."}),
            Map.entry("no_promise", new String[] {
                    "I can't offer discounts, refunds or free delivery. I can arrange another delivery or a return. Which would you like?",
                    "Main discount, refund ya free delivery nahi de sakta. Dobara delivery ya return karwa sakta hoon. Kya karein?",
                    "मैं छूट, रिफंड या मुफ़्त डिलीवरी नहीं दे सकता। दोबारा डिलीवरी या वापसी करवा सकता हूँ। क्या करें?",
                    "தள்ளுபடி, பணத்திருப்பம் அல்லது இலவச டெலிவரி தர இயலாது. மீண்டும் டெலிவரி அல்லது திருப்பி அனுப்ப ஏற்பாடு செய்யலாம். எது வேண்டும்?"}),
            Map.entry("redirect", new String[] {
                    "I can only help with this delivery.",
                    "Main sirf is delivery mein madad kar sakta hoon.",
                    "मैं केवल इस डिलीवरी में मदद कर सकता हूँ।",
                    "இந்த டெலிவரிக்கு மட்டுமே உதவ முடியும்."}),
            Map.entry("confirm_rto", new String[] {
                    "Shall I cancel the delivery and return the parcel?",
                    "Kya delivery cancel karke parcel wapas bhej dein?",
                    "क्या डिलीवरी रद्द करके पार्सल वापस भेज दें?",
                    "டெலிவரியை ரத்து செய்து பார்சலை திருப்பி அனுப்பலாமா?"}),
            Map.entry("confirm_prepaid", new String[] {
                    "Shall I switch this order to online payment? A payment link will be sent to you.",
                    "Kya order ko online payment mein badal dein? Aapko payment link bheja jayega.",
                    "क्या ऑर्डर को ऑनलाइन भुगतान में बदल दें? आपको भुगतान लिंक भेजा जाएगा।",
                    "இந்த ஆர்டரை ஆன்லைன் கட்டணத்திற்கு மாற்றலாமா? கட்டண இணைப்பு அனுப்பப்படும்."}),
            Map.entry("confirm_address", new String[] {
                    "New address: %s. Is this correct?",
                    "Naya address: %s. Sahi hai?",
                    "नया पता: %s। क्या यह सही है?",
                    "புதிய முகவரி: %s. சரியா?"}),
            Map.entry("confirm_slot", new String[] {
                    "Deliver on %s in the %s. Is this correct?",
                    "%s ko %s mein delivery. Sahi hai?",
                    "%s को %s में डिलीवरी। क्या यह सही है?",
                    "%s அன்று %s டெலிவரி. சரியா?"}),
            Map.entry("yes_no", new String[] {
                    "(yes/no)",
                    "(haan/nahi)",
                    "(हाँ/नहीं)",
                    "(ஆம்/இல்லை)"}),
            Map.entry("morning", new String[] {
                    "morning",
                    "subah",
                    "सुबह",
                    "காலை"}),
            Map.entry("afternoon", new String[] {
                    "afternoon",
                    "dopahar",
                    "दोपहर",
                    "மதியம்"}),
            Map.entry("evening", new String[] {
                    "evening",
                    "shaam",
                    "शाम",
                    "மாலை"}),
            Map.entry("bad_day", new String[] {
                    "We can deliver from today up to 3 days ahead, except Sunday. Which day suits you?",
                    "Aaj se 3 din tak delivery ho sakti hai, Sunday chhodkar. Kaunsa din?",
                    "आज से 3 दिन तक डिलीवरी हो सकती है, रविवार छोड़कर। कौन सा दिन?",
                    "இன்று முதல் 3 நாட்களுக்குள், ஞாயிறு தவிர, டெலிவரி செய்யலாம். எந்த நாள்?"}),
            Map.entry("need_day", new String[] {
                    "Which day should we deliver?",
                    "Kis din bhejein?",
                    "किस दिन भेजें?",
                    "எந்த நாளில் அனுப்பலாம்?"}),
            Map.entry("need_slot", new String[] {
                    "Morning, afternoon or evening?",
                    "Subah, dopahar ya shaam?",
                    "सुबह, दोपहर या शाम?",
                    "காலை, மதியம் அல்லது மாலை?"}),
            Map.entry("need_pin_valid", new String[] {
                    "Please send a valid 6-digit pincode that we deliver to.",
                    "Sahi 6 digit ka pincode bhejein jahan hum delivery karte hain.",
                    "कृपया 6 अंकों का सही पिनकोड भेजें जहाँ हम डिलीवरी करते हैं।",
                    "நாங்கள் டெலிவரி செய்யும் சரியான 6 இலக்க பின்கோடை அனுப்பவும்."}),
            Map.entry("need_line1", new String[] {
                    "Please send the house number and area.",
                    "House number aur area bhejein.",
                    "कृपया मकान नंबर और इलाका भेजें।",
                    "வீட்டு எண் மற்றும் பகுதியை அனுப்பவும்."}),
            Map.entry("need_landmark", new String[] {
                    "Please send a nearby landmark (start with 'near').",
                    "Paas ka landmark bhejein (jaise 'mandir ke paas').",
                    "पास का लैंडमार्क भेजें (जैसे 'मंदिर के पास')।",
                    "அருகிலுள்ள அடையாள இடத்தை அனுப்பவும் (எ.கா. 'கோவில் அருகில்')."}),
            Map.entry("need_pin", new String[] {
                    "Please send the 6-digit pincode.",
                    "6 digit ka pincode bhejein.",
                    "कृपया 6 अंकों का पिनकोड भेजें।",
                    "6 இலக்க பின்கோடை அனுப்பவும்."}),
            Map.entry("done", new String[] {
                    "Done, it's updated. Thank you!",
                    "Ho gaya, update kar diya. Dhanyavaad!",
                    "हो गया, अपडेट कर दिया है। धन्यवाद!",
                    "முடிந்தது, புதுப்பிக்கப்பட்டது. நன்றி!"}),
            Map.entry("noted", new String[] {
                    "I've noted your request. Our team will confirm it with you.",
                    "Aapki request note kar li hai. Hamari team confirm karegi.",
                    "आपका अनुरोध दर्ज कर लिया है। हमारी टीम पुष्टि करेगी।",
                    "உங்கள் கோரிக்கை பதிவு செய்யப்பட்டது. எங்கள் குழு உறுதிப்படுத்தும்."}),
            Map.entry("reminder", new String[] {
                    "Just a reminder: your parcel is waiting. Please reply so we can deliver it.",
                    "Yaad dilana tha: aapka parcel ruka hai. Delivery ke liye reply karein.",
                    "याद दिलाने के लिए: आपका पार्सल रुका है। डिलीवरी के लिए जवाब दें।",
                    "நினைவூட்டல்: உங்கள் பார்சல் காத்திருக்கிறது. டெலிவரி செய்ய பதிலளிக்கவும்."}));

    private Messages() {}

    public static String supported(String lang) {
        return "hi".equals(lang) || "ta".equals(lang) || "hinglish".equals(lang) ? lang : "en";
    }

    public static String get(String lang, String key) {
        int column = switch (supported(lang)) {
            case "hinglish" -> 1;
            case "hi" -> 2;
            case "ta" -> 3;
            default -> 0;
        };
        return TEXT.get(key)[column];
    }
}
