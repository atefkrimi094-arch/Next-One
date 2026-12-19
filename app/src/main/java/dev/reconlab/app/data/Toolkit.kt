package dev.reconlab.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import kotlin.math.log2

/**
 * Offline helpers. Nothing here touches the network, which makes this the part of
 * the app that works on a plane and the part that never sends a secret anywhere.
 */
object Toolkit {

    private val pretty = Json { prettyPrint = true }
    private val random = SecureRandom()

    fun hashes(input: String): List<Field> = listOf(
        "MD5" to "MD5",
        "SHA-1" to "SHA-1",
        "SHA-256" to "SHA-256",
        "SHA-512" to "SHA-512",
    ).map { (label, algorithm) ->
        Field(label, digest(algorithm, input))
    }

    private fun digest(algorithm: String, input: String): String =
        MessageDigest.getInstance(algorithm)
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun encodings(input: String): List<Field> {
        val bytes = input.toByteArray(Charsets.UTF_8)
        return listOf(
            Field("Base64", Base64.getEncoder().encodeToString(bytes)),
            Field("Base64 (URL-safe)", Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)),
            Field("Hex", bytes.joinToString("") { "%02x".format(it) }),
            Field("URL encoded", Targets.encode(input)),
            Field("ROT13", rot13(input)),
            Field("Binary", bytes.joinToString(" ") { byte ->
                (byte.toInt() and 0xFF).toString(2).padStart(8, '0')
            }),
        )
    }

    fun rot13(input: String): String = input.map { character ->
        when {
            character in 'a'..'z' -> 'a' + (character - 'a' + 13) % 26
            character in 'A'..'Z' -> 'A' + (character - 'A' + 13) % 26
            else -> character
        }
    }.joinToString("")

    fun decodeBase64(input: String): String {
        val compact = input.filterNot { it.isWhitespace() }
        val padded = compact + "=".repeat((4 - compact.length % 4) % 4)
        val bytes = runCatching { Base64.getDecoder().decode(padded) }
            .recoverCatching { Base64.getUrlDecoder().decode(padded) }
            .getOrElse { throw ApiException("That is not valid Base64") }
        return String(bytes, Charsets.UTF_8)
    }

    fun decodeHex(input: String): String {
        val compact = input.filterNot { it.isWhitespace() }
        if (compact.length % 2 != 0 || compact.isEmpty() || !compact.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            throw ApiException("Hex needs an even number of 0-9 and a-f characters")
        }
        val bytes = ByteArray(compact.length / 2) { index ->
            compact.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
        return String(bytes, Charsets.UTF_8)
    }

    fun decodeUrl(input: String): String = java.net.URLDecoder.decode(input, "UTF-8")

    fun jwt(token: String): JwtInfo {
        val parts = token.trim().split('.')
        if (parts.size < 2) throw ApiException("A JWT has at least two dot-separated segments")
        val header = parseSegment(parts[0], "header")
        val payload = parseSegment(parts[1], "payload")

        val claims = payload.entries.map { entry ->
            val raw = entry.value.render()
            val dated = when (entry.key) {
                "exp", "iat", "nbf" -> (entry.value as? JsonPrimitive)?.content?.toLongOrNull()
                    ?.let { "  (${timestamp(it)})" } ?: ""
                else -> ""
            }
            Field(entry.key, raw + dated)
        }

        val warnings = mutableListOf<String>()
        val algorithm = (header["alg"] as? JsonPrimitive)?.content
        when {
            algorithm == null -> warnings += "No alg field. Treat this token as unsigned."
            algorithm.equals("none", true) -> warnings += "alg is none: the token is unsigned and must never be trusted."
        }
        val expiry = (payload["exp"] as? JsonPrimitive)?.content?.toLongOrNull()
        if (expiry == null) {
            warnings += "No exp claim, so the token never expires."
        } else if (expiry * 1000 < System.currentTimeMillis()) {
            warnings += "The token expired on ${timestamp(expiry)}."
        }
        if (parts.size == 3 && parts[2].isBlank()) {
            warnings += "The signature segment is empty."
        }

        return JwtInfo(
            header = pretty.encodeToString(JsonElement.serializer(), header),
            payload = pretty.encodeToString(JsonElement.serializer(), payload),
            claims = claims,
            warnings = warnings,
        )
    }

    private fun parseSegment(segment: String, label: String): JsonObject {
        val padded = segment + "=".repeat((4 - segment.length % 4) % 4)
        val decoded = runCatching { Base64.getUrlDecoder().decode(padded) }
            .getOrElse { throw ApiException("The $label is not valid Base64URL") }
        return runCatching { Http.json.parseToJsonElement(String(decoded, Charsets.UTF_8)) as? JsonObject }
            .getOrNull() ?: throw ApiException("The $label is not a JSON object")
    }

    private fun JsonElement.render(): String = when (this) {
        is JsonPrimitive -> content
        else -> pretty.encodeToString(JsonElement.serializer(), this)
    }

    private fun timestamp(seconds: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .format(Date(seconds * 1000))

    fun entropy(password: String): Entropy {
        if (password.isEmpty()) {
            return Entropy(0.0, "Empty", "Type something to see how much guessing it would take.")
        }
        var pool = 0
        if (password.any { it in 'a'..'z' }) pool += 26
        if (password.any { it in 'A'..'Z' }) pool += 26
        if (password.any { it.isDigit() }) pool += 10
        if (password.any { !it.isLetterOrDigit() }) pool += 33
        var bits = password.length * log2(pool.coerceAtLeast(2).toDouble())
        if (password.toSet().size <= 2) bits /= 2.5
        val label = when {
            bits < 28 -> "Very weak"
            bits < 40 -> "Weak"
            bits < 60 -> "Reasonable"
            bits < 80 -> "Strong"
            else -> "Very strong"
        }
        return Entropy(
            bits = bits,
            label = label,
            note = "This assumes a random string. Passwords people invent score lower in practice, " +
                "which is why passphrases and password managers win.",
        )
    }

    val wordCount: Int get() = words.size

    fun passphrase(wordTotal: Int, separator: String, appendDigits: Boolean): String {
        val picked = (0 until wordTotal).map { words[random.nextInt(words.size)] }
        val base = picked.joinToString(separator)
        if (!appendDigits) return base
        val digits = (1..2).joinToString("") { random.nextInt(10).toString() }
        return base + separator + digits
    }

    fun passphraseBits(wordTotal: Int): Double = wordTotal * log2(wordCount.toDouble())

    private val words: List<String> = """
        acid acorn agent alarm alley amber anchor angle anvil apple april arbor arch
        arena armor arrow aspen atlas atom attic audio autumn axis badge bagel baker
        bamboo banjo bark basil basin batch beacon beam bean beard beaver bell belt
        bench berry bike birch bird bison blade blank blaze blend blink block bloom
        blue board boat bolt bone bonus boot border bottle boulder bow braid branch
        brass bread brick bridge brisk bronze brook broom brush bubble bucket buffalo
        bugle bulb bulk bundle bunker burrow cabin cable cactus cadet cage cake camel
        camera camp canal candle candy canoe canvas canyon carbon cargo carpet carrot
        cart carve castle cave cedar cell chain chalk charm chart chase cherry chess
        chest chief chili chimney chip chord cider cinder circle city clamp clay clean
        clear cliff climb cloak clock cloud clover club coal coast coat cobra cocoa
        code coffee coin cold collar colony comb comet compass cone copper coral cord
        cork corn cosmic cotton couch cougar count court cove crane crate crater crayon
        cream creek crest crew cricket crimson crop cross crow crown crystal cube cup
        curl current curve cushion cycle dagger daily dairy daisy dance dandy dart dash
        data dawn deal deck deep deer delta denim dense depth desert design desk diamond
        dice diesel diet digital dime diner dingo dinner direct dish dive dock doctor
        dodge dollar dome donkey door double dove draft dragon drain drama draw dream
        dress drift drill drink drive drone drum duck dune dusk dust duty eagle earth
        east easy echo edge elbow elder electric element elephant elevator elite elk
        elm ember emerald empire empty engine enjoy entry equal error essay estate ether
        event exam exit expert fabric face fact factory fade fair falcon fall fame
        family fancy fang farm fast fate father fault favor feast feather feed felt
        fence fern ferry fever fiber field fig figure file fill film filter final find
        fine finger finish fire firm first fish fist five fix flag flame flash flask
        flat flavor flax fleet flesh flex flight flint flip float flock flood floor
        flour flow flower fluid flush flute foam fog foil fold folk food foot force
        forest fork form fort forum fossil fountain four fox frame free fresh frost frog
        front fuel full fund furnace future gadget gain galaxy gallery game garage garden
        garlic gas gate gather gauge gear gecko gem general gentle ghost giant gift
        ginger giraffe give glacier glad glass glaze gleam glide globe gloom glove glow
        glue goal goat gold golf gong good goose gorge gown grab grace grade grain grand
        grape graph grass gravel gray great green greet grid grill grip grit groove
        ground group grove grow guard guess guest guide guitar gulf gum gust habit hail
        hair half hall halo hammer hand handle hang happy harbor hard hare harmony harp
        harvest hash hat hatch haul haven hawk hay hazel head heal heap heart heat hedge
        heel height helm helmet herb herd hero heron hidden high hill hint hire history
        hive hobby hockey hold hole holiday hollow home honey hood hoof hook hope horizon
        horn horse host hotel hour house hub huge human humble humor hunter hurdle hut
        hydro icon idea idle image impact inch index indoor ink inner input insect
        inside iron island ivory ivy jacket jade jaguar jam jar jasmine jaw jazz jeans
        jelly jet jewel job jog join joke journal journey joy judge juice jump jungle
        junior jury karma kayak keel keen keep kernel kettle key kick kidney kind king
        kiss kite kitten kiwi knee knife knight knit knob knot know koala label labor
        lace ladder lady lake lamb lamp land lane language lantern lap large laser latch
        late laugh launch lava law lawn layer lazy lead leaf league leak lean leap learn
        lease leather leave ledge left legal lemon lend lens leopard lesson letter level
        lever liberty library license life lift light like lily lime limit line link lion
        liquid list listen little live lizard load loan lobby lobster local lock lodge
        loft logic lonely long look loop loose lord lose loud love loyal luck lumber
        lunar lunch lung lynx lyric machine magic magnet maid mail main major make mammal
        manage mango manor mantle manual maple marble march mare margin marina mark market
        marsh mask mason mast match matrix matter maze meadow meal mean measure meat
        medal media melon melt member memory mend menu mercy merge merit merry mesh
        message metal meteor meter method middle midnight milk mill mind mine mint minute
        mirror mist mix mobile model modern moist mold moment monarch money monkey month
        moon moose moral morning mosaic moss motel mother motion motor mound mount mouse
        mouth move movie mud muffin mug mule muscle museum mushroom music must mute
        mystery myth nail name narrow nation native nature navy near neat neck need
        needle neon nest net network never news next nice night nine noble node noise
        noon normal north nose note notice novel number nurse nut oak oasis oat obey
        object ocean octopus odd offer office often oil okay old olive omega onion online
        only open opera orange orbit orchard order organ origin otter ounce outer oval
        oven over owl own oxygen oyster pace pack pact paddle page pail pain paint pair
        palace pale palm panda panel panic pant paper parade parcel park parrot part
        party pass past pasta patch path patient patio patrol pattern pause pave paw pay
        peace peach peak peanut pear pearl pebble pecan pedal peel pen pencil penny
        people pepper perch perfect petal phase phone photo piano pick picnic picture pie
        piece pier pig pigeon pile pill pilot pin pine pink pint pipe pit pitch pivot
        pixel pizza place plain plane planet plant plaster plastic plate play plaza
        pleasant please pledge plenty plot plow plum plumber plunge plus pocket poem poet
        point polar pole police pond pony pool poor pop porch port portal post pot potato
        pouch pound pour powder power praise prawn pray precise prefer present press
        pretty prey price pride prime prince print prism prize probe profit program
        project prompt proof proper protect proud prove provide public pudding puff pull
        pulse pump pumpkin punch pupil puppy pure purple purpose purse push puzzle pyramid
        quail quake quality quartz queen query quest quick quiet quilt quill quote rabbit
        race rack radar radio radish raft rail rain rainbow raise raisin rake rally ramp
        ranch range rank rapid rare rate raven raw ray razor reach read ready real realm
        reason rebel recall recipe record recover red reed reef refer reflect regal
        region regret reject relax relay relief rely remain remedy remote render rent
        repair repeat reply report rescue rest result retire return reveal review reward
        rhythm ribbon rice rich ride ridge rifle right rigid ring rinse ripe ripple rise
        risk ritual rival river road roast robin robot rock rocket rodeo role roll roof
        rook room root rope rose rotate rough round route routine row royal rubber ruby
        rug rule runner rural rush rust sacred saddle safari safe sail salad salmon salon
        salt salute sample sand sandal satellite sauce sausage save saw scale scan scarf
        scene scent school science scissors scope score scout scrap screen script scroll
        sea seal search season seat second secret section seed seek select self sell send
        senior sense sentence series serve session seven shade shadow shaft shake shallow
        shape share shark sharp shave sheep sheet shelf shell shelter shield shift shine
        ship shirt shock shoe shoot shop shore short shot shoulder shout show shower
        shrimp shrine shuffle shut sibling side siege sight sigma sign signal silent silk
        silly silver similar simple since sing single sink sister site six size skate
        sketch ski skill skin skip skirt sky slab slam sleep sleeve slice slide slight
        slim slip slope slot slow small smart smash smell smile smoke smooth snack snail
        snake snap snow soap soccer social sock soda sofa soft soil solar soldier solid
        solve song soon sort soul sound soup source south space spade spare spark speak
        spear special speed spell spend sphere spice spider spike spin spine spiral
        spirit splash split spoke sponge spoon sport spot spray spread spring sprout
        spruce spur square squash stack stadium staff stage stair stake stamp stand star
        start state station stay steady steak steam steel steep steer stem step stereo
        stick still sting stitch stock stone stool stop store storm story stove straight
        strand strange straw stream street strength stretch strike string strip strong
        student study stuff style subject submit sugar suit summer summit sun sunny
        sunset super supply sure surf surge surprise survey survive swan swap swarm sway
        swear sweat sweep sweet swell swift swim swing switch sword symbol system table
        tackle tactic tag tail tailor take tale talent talk tall tank tape target task
        taste taxi tea teach team tear tech teeth tell temple tempo tender tennis tent
        term terrace test text thank theme theory thick thin thing think third thread
        three thrive throat throne throw thumb thunder ticket tide tidy tie tiger tight
        tile timber time tiny tip tire title toast today toe together token tomato tone
        tongue tonight tool tooth top topic torch total touch tough tour toward tower
        town toy trace track trade traffic trail train trait transfer trap travel tray
        treat tree trend trial tribe trick trigger trim trio trip trophy tropic trouble
        truck true trumpet trunk trust truth tube tulip tumble tuna tunnel turbo turkey
        turn turtle twelve twenty twin twist type ultra uncle under uniform union unique
        unit unite universe unless until upper urban urge usage usual utility vacant
        vacuum vague valid valley value valve van vanish vapor variety various vast vault
        vector velvet vendor venture venue verb verify verse version vessel veteran veto
        vibrant vice video view village vine vintage vinyl violet violin virtual virus
        visible vision visit visual vital vivid vocal voice void volcano volume vote
        voyage wage wagon waist wait wake walk wall walnut walrus wander want ward warm
        warn wash wasp waste watch water wave wax weak wealth weapon wear weather weave
        web wedge week weigh weird welcome weld well west wet whale wheat wheel whisper
        whistle white whole wide widget width wild willow wind window wine wing wink
        winner winter wire wisdom wise wish wizard wolf woman wonder wood wool word work
        world worry worth wrap wreck wrist write wrong yard yarn year yellow yield yoga
        yogurt young youth zebra zero zone zoo
    """.trim().split(Regex("\\s+")).distinct()
}
