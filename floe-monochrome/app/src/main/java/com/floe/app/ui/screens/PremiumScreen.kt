package com.floe.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floe.app.R
import com.floe.app.ui.components.LocalBottomInset
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.PillButton

/** One made-up plan: a ribbon, its name, the price, the fine print and what it "includes". */
private data class Plan(
    val name: String,
    val ribbon: String,
    val price: String,
    val was: String?,
    val perks: List<String>,
    val small: String,
    val colour: Color,
    val button: String,
)

private val PLANS = listOf(
    Plan(
        "Individual", "₣0 for 0 months", "$1,299.99 / month", null,
        listOf("1 Premium account", "Play music you already own", "Cancel anytime*"),
        "*Cancelling is $9,999. Floe never had ads, and Premium removes them anyway.",
        Color(0xFF3FA9F5), "Try 0 months for $1,299.99",
    ),
    Plan(
        "Student", "Proof of enrolment required", "$3,499 / month", "$3,498",
        listOf("1 verified Premium account", "Enrolment at an accredited university on the Moon", "Includes a free textbook you'll never open"),
        "Offer only for students. And their parents' card.",
        Color(0xFFFF9EC8), "Get Premium Student",
    ),
    Plan(
        "Duo", "For couples, verified by a notary", "$4,800 / month", null,
        listOf("2 Premium accounts", "Must share a Wi-Fi password and a last name", "Duo Mix: both your tastes, neither of you happy"),
        "Breaking up voids the plan and sends both of you an invoice.",
        Color(0xFFFFC862), "Get Premium Duo",
    ),
    Plan(
        "Family", "Up to 6 accounts, 1 opinion", "$18,000 / month", "$17,999.99",
        listOf("6 Premium accounts", "Block explicit music, and also uncles", "One (1) family meeting a year, minutes included"),
        "Family members must live at the same address and agree on the car's music.",
        Color(0xFFA5BBD1), "Get Premium Family",
    ),
    Plan(
        "Platinum Iceberg", "Limited: 1 left", "$1,000,000,000 once", null,
        listOf("An actual iceberg, delivered", "Hear your music colder", "Lossless; melting not covered"),
        "Shipping and handling: one more iceberg.",
        Color(0xFF7FDBFF), "Reserve my iceberg",
    ),
)

/** Deals, each worse than paying nothing. */
private val DEALS = listOf(
    "Limited time: 0% off" to "Every plan, this week only. Next week too.",
    "Buy 3 months, get the 4th at full price" to "That's a whole extra month of full price.",
    "Unlock the pause button" to "$2.99 a pause. Bundle of 10 for $34.99.",
    "Skip ads" to "Floe has no ads. Pay $49.99 a month to keep it that way.",
    "Lossless Plus" to "Hear the silence between songs in 24-bit, $199 a month.",
    "Shuffle that actually shuffles" to "$500, once. Results not guaranteed.",
)

private val DECLINED = listOf(
    "Your bank declined, wisely",
    "Payment failed: your card laughed",
    "We've told your accountant",
    "Processing… just kidding, it's free",
    "Floe is free. It was always free",
    "Added to cart. There is no cart",
)

/** A joke Premium page, as on Spotify but with absurd prices. Nothing is sold or sent. */
@Composable
fun PremiumScreen() {
    val app = LocalFloe.current
    val scheme = MaterialTheme.colorScheme
    val said = androidx.compose.runtime.remember { intArrayOf(0) }
    fun decline() { app.say(DECLINED[said[0]++ % DECLINED.size]) }

    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFF1E5E8C), scheme.background)))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 24.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_floe_mark), null, tint = Color.White, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Premium", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        "Listen without limits. Pay without them too.",
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("$1,299.99 for 0 months of Premium Individual. Then even more.", color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = ::decline,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Try 0 months for $1,299.99", fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Premium Individual only. $1,299.99/month after, and also before. Terms apply, and so does gravity. " +
                            "This is a joke: Floe is free, and nothing here can be bought.",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f),
                    )
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp)) {
                Text("Why join Premium?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                listOf(
                    "Ad-free music listening, as it already was",
                    "Download to listen offline, as you already can",
                    "Play songs in any order, for an extra fee",
                    "Hear your own server, now with a monthly bill",
                ).forEach { line ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.primary))
                        Spacer(Modifier.width(12.dp))
                        Text(line, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        item { Text("Available plans", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp)) }
        items(PLANS) { plan -> PlanCard(plan, ::decline) }
        item { Text("Deals", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)) }
        items(DEALS) { (title, body) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(16.dp))
                PillButton("Claim", ::decline)
            }
        }
        item {
            Text(
                "None of this is real. Floe has no Premium, takes no payments and sends nothing anywhere. Turn this tab off in Developer options.",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            Spacer(Modifier.height(LocalBottomInset.current + 16.dp))
        }
    }
}

@Composable
private fun PlanCard(plan: Plan, onBuy: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(scheme.surfaceContainerHigh),
    ) {
        Box(Modifier.clip(RoundedCornerShape(bottomEnd = 8.dp)).background(plan.colour).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(plan.ribbon, color = Color.Black, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_floe_mark), null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Premium", fontWeight = FontWeight.Bold)
            }
            Text(plan.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = plan.colour)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(plan.price, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (plan.was != null) {
                    Text(plan.was, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textDecoration = TextDecoration.LineThrough)
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
            Spacer(Modifier.height(12.dp))
            plan.perks.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onBuy,
                colors = ButtonDefaults.buttonColors(containerColor = plan.colour, contentColor = Color.Black),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(plan.button, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(10.dp))
            Text(plan.small, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}
