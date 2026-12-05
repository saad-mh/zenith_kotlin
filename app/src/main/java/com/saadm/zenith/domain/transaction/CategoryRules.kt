package com.saadm.zenith.domain.transaction

import com.saadm.zenith.data.entity.CategoryEntity

/** Words in a merchant's name, and the category names they point to, best first. */
private class Rule(vararg val into: String, words: String) {
    val pattern = Regex(
        words.split(',').joinToString("|") { word(it.trim()) },
        RegexOption.IGNORE_CASE
    )
}

// A short word must stand alone ("ola", not "Olam"); a longer one may run on ("swiggystores").
private fun word(text: String): String =
    "(?<![a-z])" + Regex.escape(text) + if (text.length <= 4) "(?![a-z])" else ""

// Order matters: "swiggy instamart" is groceries, "uber eats" food, "amazon prime" entertainment.
// shortcut: a fixed list of common Indian merchants; make it editable if people want their own words.
private val rules = listOf(
    Rule(
        "Groceries", "Grocery", "Food",
        words = "instamart,bigbasket,blinkit,zepto,jiomart,dmart,d mart,grofers,grocery,groceries,supermarket," +
            "supermart,kirana,provision,reliance fresh,reliance smart,dairy,milk,vegetable,fruits"
    ),
    Rule(
        "Entertainment", "Subscriptions", "Misc",
        words = "netflix,spotify,hotstar,amazon prime,primevideo,youtube,bookmyshow,pvr,pvrinox,inox,cinema," +
            "playstation,google play,steam games"
    ),
    Rule(
        "Food", "Dining",
        words = "swiggy,zomato,uber eats,ubereats,domino,pizza,mcdonald,kfc,burger,starbucks,cafe,coffee," +
            "restaurant,dhaba,bakery,biryani,eatery,sweets,juice,chai,chaayos,tea,canteen,mess,foods,food," +
            "kitchen,subway,eatclub,faasos"
    ),
    Rule(
        "Transport", "Travel", "Fuel",
        words = "uber,ola,olacabs,rapido,irctc,redbus,metro,dmrc,bmtc,petrol,fuel,hpcl,bpcl,iocl,indian oil," +
            "indianoil,bharat petroleum,hindustan petroleum,shell,fastag,parking,toll,makemytrip,goibibo,indigo," +
            "air india,namma yatri,cabs"
    ),
    Rule(
        "Utilities", "Bills",
        words = "airtel,jio,jiofiber,vodafone,bsnl,electricity,bescom,msedcl,tata power,adani electricity," +
            "torrent power,broadband,fibernet,recharge,dth,tataplay,water board,gas,indane,bharatgas"
    ),
    Rule(
        "Health", "Medical", "Healthcare", "Misc",
        words = "pharmacy,pharma,medical,chemist,apollo,medplus,1mg,pharmeasy,netmeds,hospital,clinic,diagnostic"
    ),
    Rule(
        "Shopping", "Misc",
        words = "amazon,flipkart,myntra,ajio,meesho,nykaa,decathlon,croma,ikea,zudio,trends,lifestyle"
    ),
    Rule("Salary", words = "salary,payroll"),
    Rule("Bonus", words = "bonus")
)

/**
 * A category for a name nobody has filed before: one of the user's own [categories] if the name says
 * it ("HOUSE RENT" to Rent), else what the built-in rules point to, if the user has such a category.
 */
fun ruleCategory(name: String, categories: List<CategoryEntity>): Long? {
    val own = categories.firstOrNull {
        it.name.length >= 3 && Regex("(?<![a-z])" + Regex.escape(it.name) + "(?![a-z])", RegexOption.IGNORE_CASE)
            .containsMatchIn(name)
    }
    if (own != null) return own.id
    val rule = rules.firstOrNull { it.pattern.containsMatchIn(name) } ?: return null
    return rule.into.firstNotNullOfOrNull { wanted -> categories.firstOrNull { it.name.equals(wanted, ignoreCase = true) } }?.id
}
