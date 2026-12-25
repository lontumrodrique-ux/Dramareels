package com.lontum.dramareels

/** What we ask Gemini (free) to write or improve a comedy cartoon script. */
object ComicPrompts {

    private const val FORMAT = """
SCRIPT FORMAT (follow exactly, one item per line):
Title: <short catchy title with 1 or 2 emoji>
@<Name>: <look: gender and age, skin tone, hairstyle (for men usually leave it out: plain round head; or messy spiky hair, short hair, afro, grey hair; for women long hair, braids, bun, ponytail, headwrap...), clothes (shirt, suit, dress, kaba, white lab coat, school uniform...) with colours, glasses/beard/moustache if any>
Place: <one of: office, living_room, bedroom, classroom, street, market, restaurant, hospital, village, church, beach, kitchen, police_station, court, court_outside> [add ", night" for night]
<Name> (<directions>): <what they say, ending with 1 fitting emoji>

Directions in brackets use these words only:
- position: sitting, lying, standing (lying = on a couch; sitting = in an armchair)
- feeling: happy, sad, angry, shocked, scared, dizzy, love, smug, laughing
- action: walks in, walks out, jumps (at most ONCE in the whole script), waves, pointing, arms crossed, hands on hips, shrug, facepalm, on the phone, crying, thinking, scratching head, praying, dancing, writing, clapping, bangs gavel (judge only), winks, rolls eyes, eyes closed, sleeping, dies (then the eyes stay closed)
In a court, a character named Judge (red judge robe, court wig) sits at the high bench and a Lawyer wears "black court gown, court wig".
Example line:  Doctor (sitting, shocked): Wait... what? 😳
Use "Narrator: ..." only if really needed. At most 3 characters. A new "Place:" line starts a new scene (max 3 scenes).
"""

    fun write(idea: String, language: String): String = """
You write very funny short cartoon skits for TikTok and Facebook Reels (like popular stick-figure comedy animations).
Write ONE complete skit about: $idea
Language of the dialogue: $language. Audience: Africa (Cameroon) and the world; keep it family friendly.
Length: 8 to 14 lines, about 35 to 60 seconds. Start with a hook in the first line, build up the joke, and end with a strong punchline or a twist.
Give every line a direction so the characters act it out. Mix calm lines and big reactions: most lines need only a feeling and one simple gesture,
and the listener's short shocked or confused reply is often the funniest moment. Keep each line under 12 words. Never use the same action twice in a row.
$FORMAT
Reply ONLY with JSON: {"script": "<the whole script, lines separated by \n>"}
"""

    fun direct(script: String): String = """
Here is a short comedy cartoon script. Rewrite it in the script format below WITHOUT changing the words the characters say
(you may only fix obvious spelling). Add: a Title line if missing, an @ line describing each character's look, a Place line,
keep any "voice <Name>" already written on an @ line,
and directions in brackets for EVERY line that fit what is said (position, feeling, action). Add one fitting emoji at the end of each line if it has none.
$FORMAT
The script:
---
$script
---
Reply ONLY with JSON: {"script": "<the whole script, lines separated by \n>"}
"""
}
