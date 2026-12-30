package com.erocore.xoarena

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import java.time.LocalDate

private val Night = Color(0xFF090B19)
private val Panel = Color(0xFF15172D)
private val Raised = Color(0xFF242744)
private val Neon = Color(0xFF55E8FF)
private val Amber = Color(0xFFFFB84D)
private val Muted = Color(0xFF9DAEC4)
private val Paper = Color(0xFFF2F6FC)
private val Ink = Color(0xFF172338)

class MainActivity : ComponentActivity() {
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private val bannerId = "ca-app-pub-3940256099942544/6300978111"
    private val interstitialId = "ca-app-pub-3940256099942544/1033173712"
    private val rewardedId = "ca-app-pub-3940256099942544/5224354917"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MobileAds.initialize(this) {}
        loadInterstitial()
        loadRewarded()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Neon, secondary = Amber, background = Night, surface = Panel)) {
                var showLaunch by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(1900)
                    showLaunch = false
                }
                if (showLaunch) {
                    AnimatedLaunchScreen()
                } else {
                    ArenaApp(bannerId, { tone(it) }, { showInterstitial() }, { earned -> showRewarded(earned) })
                }
            }
        }
    }
    private fun tone(type: Int) {
        try {
            val player = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
            player.startTone(type, 110)
            android.os.Handler(mainLooper).postDelayed({ player.release() }, 180)
        } catch (_: Exception) { }
    }
    private fun loadInterstitial() {
        InterstitialAd.load(this, interstitialId, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
            override fun onAdFailedToLoad(error: LoadAdError) { interstitial = null }
        })
    }
    private fun showInterstitial() {
        interstitial?.show(this)
        interstitial = null
        loadInterstitial()
    }
    private fun loadRewarded() {
        RewardedAd.load(this, rewardedId, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) { rewarded = ad }
            override fun onAdFailedToLoad(error: LoadAdError) { rewarded = null }
        })
    }
    private fun showRewarded(onEarned: () -> Unit) {
        val ad = rewarded
        if (ad == null) {
            Toast.makeText(this, "Reward video is loading. Try again shortly.", Toast.LENGTH_SHORT).show()
            loadRewarded()
            return
        }
        ad.show(this) { onEarned() }
        rewarded = null
        loadRewarded()
    }
}

private fun winner(board: List<String>): String? {
    val lines = listOf(listOf(0,1,2),listOf(3,4,5),listOf(6,7,8),listOf(0,3,6),listOf(1,4,7),listOf(2,5,8),listOf(0,4,8),listOf(2,4,6))
    return lines.firstNotNullOfOrNull { line ->
        val mark = board[line[0]]
        if (mark.isNotEmpty() && line.all { board[it] == mark }) mark else null
    }
}
private fun minimax(board: List<String>, maximizing: Boolean): Int {
    val result = winner(board)
    if (result == "O") return 10
    if (result == "X") return -10
    if (board.all { it.isNotEmpty() }) return 0
    val scores = board.indices.filter { board[it].isEmpty() }.map { index ->
        val next = board.toMutableList()
        next[index] = if (maximizing) "O" else "X"
        minimax(next, !maximizing) + if (maximizing) -1 else 1
    }
    return if (maximizing) scores.maxOrNull() ?: 0 else scores.minOrNull() ?: 0
}
private fun bestHardMove(board: List<String>): Int =
    board.indices.filter { board[it].isEmpty() }.maxByOrNull { index ->
        val next = board.toMutableList()
        next[index] = "O"
        minimax(next, false)
    } ?: -1

private fun hintMove(board: List<String>): Int {
    val open = board.indices.filter { board[it].isEmpty() }
    fun win(mark: String) = open.firstOrNull { i ->
        val test = board.toMutableList(); test[i] = mark; winner(test) == mark
    }
    return win("X") ?: win("O") ?: if (4 in open) 4 else open.firstOrNull() ?: -1
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArenaApp(bannerId: String, onSound: (Int) -> Unit, onInterstitial: () -> Unit, onReward: (() -> Unit) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("xo_arena_data", 0) }
    var board by rememberSaveable { mutableStateOf(List(9) { "" }) }
    var finishedResult by rememberSaveable { mutableStateOf<String?>(null) }
    var turn by rememberSaveable { mutableStateOf("X") }
    var mode by rememberSaveable { mutableStateOf("AI") }
    var difficulty by rememberSaveable { mutableStateOf("Medium") }
    var page by rememberSaveable { mutableStateOf("Home") }
    var xWins by remember { mutableIntStateOf(prefs.getInt("x", 0)) }
    var oWins by remember { mutableIntStateOf(prefs.getInt("o", 0)) }
    var draws by remember { mutableIntStateOf(prefs.getInt("d", 0)) }
    var wins by remember { mutableIntStateOf(prefs.getInt("wins", 0)) }
    var games by remember { mutableIntStateOf(prefs.getInt("games", 0)) }
    var sound by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
    var status by rememberSaveable { mutableStateOf("Your move") }
    var hintIndex by rememberSaveable { mutableIntStateOf(-1) }
    var hintUnlocked by rememberSaveable { mutableStateOf(false) }
    var challengeDone by remember { mutableStateOf(prefs.getBoolean("challenge_${LocalDate.now()}", false)) }
    var history by remember { mutableStateOf(prefs.getString("history", "")!!.split("\n").filter { it.isNotBlank() }) }
    var achievements by remember { mutableStateOf(prefs.getStringSet("achievements", emptySet())!!.toSet()) }
    var confirmReset by remember { mutableStateOf(false) }

    val bg = if (dark) Night else Paper
    val card = if (dark) Panel else Color.White
    val raised = if (dark) Raised else Color(0xFFE5EDF7)
    val fg = if (dark) Color.White else Ink
    val muted = if (dark) Muted else Color(0xFF60718A)

    fun save() {
        prefs.edit().putInt("x",xWins).putInt("o",oWins).putInt("d",draws).putInt("wins",wins).putInt("games",games)
            .putBoolean("sound",sound).putBoolean("dark",dark).apply()
    }
    fun award(key: String) {
        if (key !in achievements) { achievements = achievements + key; prefs.edit().putStringSet("achievements",achievements).apply() }
    }
    fun resetRound() { board=List(9){""}; turn="X"; status="Your move"; hintIndex=-1; hintUnlocked=false; finishedResult=null }
    fun finish(result: String) {
        games++
        val label = when(result) {
            "X" -> { xWins++; if (mode == "AI") { wins++; award("first_win"); if (wins >= 5) award("five_wins") }; "X won" }
            "O" -> { oWins++; "O won" }
            else -> { draws++; "Draw" }
        }
        award("first_match")
        if(games>=10) award("ten_matches")
        history=(listOf("\${LocalDate.now()} • $mode • $label")+history).take(30)
        prefs.edit().putString("history",history.joinToString("\n")).apply()
        if(mode=="AI" && result=="X") {
            challengeDone=true
            prefs.edit().putBoolean("challenge_\${LocalDate.now()}",true).apply()
            award("daily_challenge")
        }
        save()
        status=when(result){"X"->if(mode=="AI")"You win!" else "Player X wins!";"O"->if(mode=="AI")"Computer wins!" else "Player O wins!";else->"It's a draw!"}
        finishedResult=result
        if(sound) onSound(if(result=="D") ToneGenerator.TONE_PROP_NACK else ToneGenerator.TONE_PROP_ACK)
        if(games%3==0) onInterstitial()
    }
    fun aiMove(current: List<String>) {
        val open=current.indices.filter{current[it].isEmpty()}
        if(open.isEmpty()) return
        fun win(mark:String)=open.firstOrNull{i->val t=current.toMutableList();t[i]=mark;winner(t)==mark}
        val pick=when(difficulty) {
            "Easy"->open.random()
            "Hard"->bestHardMove(current)
            else->win("O")?:win("X")?:if(4 in open)4 else (listOf(0,2,6,8).filter{it in open}.randomOrNull()?:open.random())
        }
        val next=current.toMutableList(); next[pick]="O"; board=next
        if(sound) onSound(ToneGenerator.TONE_PROP_BEEP)
        when { winner(board)!=null->finish("O"); board.all{it.isNotEmpty()}->finish("D"); else->{turn="X";status="Your move"} }
    }
    fun play(index:Int) {
        if(index !in 0..8 || finishedResult!=null || board[index].isNotEmpty() || winner(board)!=null || board.all{it.isNotEmpty()}) return
        hintIndex=-1; hintUnlocked=false
        val next=board.toMutableList(); next[index]=turn; board=next
        if(sound) onSound(ToneGenerator.TONE_PROP_BEEP)
        when {
            winner(board)!=null->finish(turn)
            board.all{it.isNotEmpty()}->finish("D")
            else->{turn=if(turn=="X")"O" else "X";status=if(mode=="AI"&&turn=="O")"AI is thinking…" else "$turn's turn";if(mode=="AI"&&turn=="O")aiMove(board)}
        }
    }

    LaunchedEffect(finishedResult) {
        if (finishedResult != null) {
            kotlinx.coroutines.delay(2600)
            resetRound()
        }
    }
    val nav=listOf("Home" to Icons.Default.Home,"Play" to Icons.Default.SportsEsports,"Stats" to Icons.Default.QueryStats,"Awards" to Icons.Default.EmojiEvents,"History" to Icons.Default.History)
    Scaffold(
        modifier=Modifier.fillMaxSize(),
        containerColor=bg,
        contentWindowInsets=WindowInsets.safeDrawing,
        topBar={
            CenterAlignedTopAppBar(
                title={Column(horizontalAlignment=Alignment.CenterHorizontally){Text("XO ARENA",fontWeight=FontWeight.Black,letterSpacing=2.sp,fontSize=18.sp);Text("THINK FAST • PLAY SMART",fontSize=9.sp,color=muted,letterSpacing=1.sp)}},
                actions={
                    IconButton(onClick={sound=!sound;save()}){Icon(if(sound)Icons.Default.VolumeUp else Icons.Default.VolumeOff,"Sound",tint=Neon)}
                    IconButton(onClick={dark=!dark;save()}){Icon(if(dark)Icons.Default.LightMode else Icons.Default.DarkMode,"Theme",tint=Amber)}
                },
                colors=TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor=bg,titleContentColor=fg)
            )
        },
        bottomBar={
            NavigationBar(containerColor=card,tonalElevation=10.dp) {
                nav.forEach{(label,icon)->
                    NavigationBarItem(selected=page==label,onClick={page=label},icon={Icon(icon,label)},label={Text(label,fontSize=9.sp,fontWeight=FontWeight.SemiBold)},
                        colors=NavigationBarItemDefaults.colors(selectedIconColor=Night,selectedTextColor=Neon,indicatorColor=Neon,unselectedIconColor=muted,unselectedTextColor=muted))
                }
            }
        }
    ){ padding->
        Box(Modifier.fillMaxSize().padding(padding).background(bg)){
            when(page){
                "Home"->HomeScreen(fg,muted,card,xWins,oWins,games,challengeDone,{page="Play"},{mode=it;resetRound();page="Play"})
                "Play"->GameScreen(fg,muted,card,raised,board,turn,status,mode,difficulty,hintIndex,hintUnlocked,bannerId,
                    {mode=it;resetRound()},{difficulty=it},{play(it)},{resetRound()},
                    
                    {if(hintUnlocked){hintIndex=hintMove(board);status="Hint highlighted — make your move!"}else onReward{hintUnlocked=true;hintIndex=hintMove(board);status=if(hintIndex>=0)"Hint ready — play the glowing square!" else "No hint available."}})
                "Stats"->StatsScreen(fg,muted,card,raised,xWins,oWins,draws,games,wins){confirmReset=true}
                "Awards"->AwardsScreen(fg,muted,card,raised,challengeDone,achievements)
                else->HistoryScreen(fg,muted,card,history)
            }
        }
    }
    if (finishedResult != null) {
        val result = finishedResult!!
        val headline = when (result) {
            "X" -> if (mode == "AI") "YOU WIN!" else "PLAYER X WINS!"
            "O" -> if (mode == "AI") "COMPUTER WINS!" else "PLAYER O WINS!"
            else -> "IT'S A DRAW!"
        }
        AlertDialog(
            onDismissRequest = { resetRound() },
            icon = { Icon(Icons.Default.EmojiEvents, null, tint = Amber, modifier = Modifier.size(42.dp)) },
            title = { Text(headline, fontWeight = FontWeight.Black, textAlign = TextAlign.Center) },
            text = { Text(if (result == "D") "Great match! A new round is starting." else "Congratulations! Get ready for the next round.", textAlign = TextAlign.Center) },
            confirmButton = { TextButton(onClick = { resetRound() }) { Text("Play next round", color = Neon) } },
            containerColor = card,
            titleContentColor = fg,
            textContentColor = muted
        )
    }
    if(confirmReset) AlertDialog(
        onDismissRequest={confirmReset=false},
        title={Text("Reset all records?")},
        text={Text("This clears scores, achievements and match history on this device.")},
        confirmButton={TextButton(onClick={xWins=0;oWins=0;draws=0;games=0;wins=0;history=emptyList();achievements=emptySet();challengeDone=false;prefs.edit().clear().apply();save();confirmReset=false}){Text("Reset",color=Amber)}},
        dismissButton={TextButton(onClick={confirmReset=false}){Text("Cancel")}}
    )
}

@Composable
private fun HomeScreen(fg:Color,muted:Color,panel:Color,x:Int,o:Int,games:Int,challenge:Boolean,onPlay:()->Unit,onMode:(String)->Unit){
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(17.dp)){
        Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
            Text("THE ULTIMATE XO BATTLE",color=Neon,fontSize=10.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=2.2.sp)
            Text("MAKE YOUR\nNEXT MOVE COUNT.",color=fg,fontSize=31.sp,lineHeight=35.sp,fontWeight=FontWeight.Black,letterSpacing=(-.7).sp)
            Text("Challenge the AI or face off with a friend.",color=muted,fontSize=13.sp)
        }
        Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(26.dp),colors=CardDefaults.cardColors(containerColor=panel),border=BorderStroke(1.dp,Neon.copy(alpha=.22f)),elevation=CardDefaults.cardElevation(12.dp)){
            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF39256B),Color(0xFF17294A),Color(0xFF642D59)))).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){Text("X",color=Neon,fontSize=52.sp,fontWeight=FontWeight.Black);Text("  VS  ",color=Color.White);Text("O",color=Amber,fontSize=52.sp,fontWeight=FontWeight.Black)}
                Text("ENTER THE ARENA",color=Color.White,fontWeight=FontWeight.Black,fontSize=19.sp,letterSpacing=1.sp)
                Text("OUTSMART THE AI. OWN THE BOARD.",color=Color.White.copy(alpha=.82f),fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp)
                Button(onClick=onPlay,modifier=Modifier.fillMaxWidth().height(52.dp),shape=RoundedCornerShape(15.dp),colors=ButtonDefaults.buttonColors(containerColor=Neon,contentColor=Night),elevation=ButtonDefaults.buttonElevation(7.dp)){Text("START PLAYING  →",fontWeight=FontWeight.Black,letterSpacing=1.2.sp)}
            }
        }
        Text("QUICK START",color=muted,fontWeight=FontWeight.Bold,fontSize=10.sp,letterSpacing=1.5.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            QuickCard("VS COMPUTER","Choose difficulty",Icons.Default.SmartToy,Neon,panel,Modifier.weight(1f)){onMode("AI")}
            QuickCard("2 PLAYERS","Play with a friend",Icons.Default.People,Amber,panel,Modifier.weight(1f)){onMode("2 Players")}
        }
        Text("YOUR OVERVIEW",color=muted,fontWeight=FontWeight.Bold,fontSize=10.sp,letterSpacing=1.5.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            MiniStat("X WINS",x.toString(),Neon,panel,Modifier.weight(1f));MiniStat("O WINS",o.toString(),Amber,panel,Modifier.weight(1f));MiniStat("MATCHES",games.toString(),Color(0xFF91B8FF),panel,Modifier.weight(1f))
        }
        Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(18.dp)){
            Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(Icons.Default.EmojiEvents,null,tint=Amber,modifier=Modifier.size(30.dp));Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)){Text("DAILY CHALLENGE",color=fg,fontWeight=FontWeight.Bold);Text("Win one match against the AI today.",color=muted,fontSize=10.sp)}
                Text(if(challenge)"DONE ✓" else "OPEN",color=if(challenge)Neon else Amber,fontWeight=FontWeight.Black,fontSize=9.sp)
            }
        }
    }
}
@Composable
private fun QuickCard(title:String,subtitle:String,icon:androidx.compose.ui.graphics.vector.ImageVector,tint:Color,panel:Color,modifier:Modifier,onClick:()->Unit){
    Card(modifier.height(130.dp).clickable(onClick=onClick),colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(18.dp),border=BorderStroke(1.dp,tint.copy(alpha=.25f)),elevation=CardDefaults.cardElevation(8.dp)){
        Column(Modifier.fillMaxSize().padding(13.dp),verticalArrangement=Arrangement.SpaceBetween){Icon(icon,null,modifier=Modifier.size(26.dp),tint=tint);Column{Text(title,color=Color.White,fontWeight=FontWeight.Black,fontSize=11.sp);Text(subtitle,color=Muted,fontSize=9.sp)}}
    }
}

@Composable
private fun GameScreen(fg:Color,muted:Color,panel:Color,raised:Color,board:List<String>,turn:String,status:String,mode:String,difficulty:String,hint:Int,hintUnlocked:Boolean,bannerId:String,
    onMode:(String)->Unit,onDifficulty:(String)->Unit,onPlay:(Int)->Unit,onNew:()->Unit,onHint:()->Unit){
    var bannerView by remember { mutableStateOf<AdView?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            bannerView?.destroy()
            bannerView = null
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Column{Text("MATCH ROOM",color=Neon,fontSize=9.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp);Text("Play your best move.",color=fg,fontSize=20.sp,fontWeight=FontWeight.Black)}
            Surface(color=panel,shape=CircleShape,border=BorderStroke(1.dp,Neon.copy(alpha=.35f))){Text(if(mode=="AI")"CPU MATCH" else "LOCAL MATCH",color=Neon,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(horizontal=10.dp,vertical=7.dp))}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){ScorePill("PLAYER X","X",Neon,panel,Modifier.weight(1f));ScorePill(if(mode=="AI")"COMPUTER" else "PLAYER O","O",Amber,panel,Modifier.weight(1f))}
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
            FilterChip(selected=mode=="AI",onClick={onMode("AI")},label={Text("VS AI")})
            FilterChip(selected=mode=="2 Players",onClick={onMode("2 Players")},label={Text("2 Players")})
            if(mode=="AI"){
                Spacer(Modifier.weight(1f));var expanded by remember{mutableStateOf(false)}
                Box{TextButton(onClick={expanded=true}){Text(difficulty,color=Amber,fontSize=11.sp);Icon(Icons.Default.ExpandMore,null,tint=Amber)}
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){listOf("Easy","Medium","Hard").forEach{DropdownMenuItem(text={Text(it)},onClick={onDifficulty(it);expanded=false})}}
                }
            }
        }
        Card(Modifier.fillMaxWidth().animateContentSize(),colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(24.dp),border=BorderStroke(1.dp,Neon.copy(alpha=.2f)),elevation=CardDefaults.cardElevation(13.dp)){
            Column(Modifier.fillMaxWidth().padding(13.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(status,color=fg,fontWeight=FontWeight.Black,fontSize=16.sp,textAlign=TextAlign.Center)
                Text(if(winner(board)!=null||board.all{it.isNotEmpty()})"ROUND COMPLETE" else "CURRENT TURN • $turn",color=muted,fontSize=9.sp,letterSpacing=1.sp)
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    for(r in 0..2)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        for(c in 0..2){
                            val i=r*3+c;val mark=board[i];val isHint=hint==i&&mark.isEmpty()
                            val tile=when{isHint->Neon.copy(alpha=.3f);mark=="X"->Neon.copy(alpha=.14f);mark=="O"->Amber.copy(alpha=.14f);else->raised}
                            Card(Modifier.weight(1f).aspectRatio(1f).clickable{onPlay(i)},shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=tile),border=BorderStroke(if(isHint)2.dp else 1.dp,if(isHint)Neon else Color.White.copy(alpha=.05f)),elevation=CardDefaults.cardElevation(if(isHint)10.dp else 5.dp)){
                                Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){if(mark.isNotEmpty())Text(mark,color=if(mark=="X")Neon else Amber,fontSize=43.sp,fontWeight=FontWeight.Black) else if(isHint)Icon(Icons.Default.TipsAndUpdates,null,tint=Neon,modifier=Modifier.size(27.dp)) else Text("·",color=muted.copy(alpha=.3f),fontSize=28.sp)}
                            }
                        }
                    }
                }
                if(hintUnlocked&&hint>=0){Spacer(Modifier.height(7.dp));Text("HINT READY • PLAY THE GLOWING SQUARE",color=Neon,fontSize=9.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)}
                Spacer(Modifier.height(12.dp))
                Button(onClick=onNew,modifier=Modifier.fillMaxWidth().height(46.dp),shape=RoundedCornerShape(13.dp),colors=ButtonDefaults.buttonColors(containerColor=Neon,contentColor=Night),elevation=ButtonDefaults.buttonElevation(5.dp)){Icon(Icons.Default.Refresh,null);Spacer(Modifier.width(4.dp));Text("New round",fontWeight=FontWeight.Bold)}
                OutlinedButton(onClick=onHint,modifier=Modifier.fillMaxWidth().height(44.dp),shape=RoundedCornerShape(13.dp),border=BorderStroke(1.dp,Amber.copy(alpha=.7f)),colors=ButtonDefaults.outlinedButtonColors(contentColor=Amber)){Icon(Icons.Default.Lightbulb,null);Spacer(Modifier.width(6.dp));Text(if(hintUnlocked)"Show hint" else "Watch reward ad for a hint",fontWeight=FontWeight.Bold,fontSize=12.sp)}
            }
        }
        AndroidView(factory={ctx->AdView(ctx).apply{setAdSize(AdSize.BANNER);adUnitId=bannerId;loadAd(AdRequest.Builder().build());bannerView=this}},modifier=Modifier.fillMaxWidth().height(52.dp))
        Text("Google test ads are enabled for development.",color=muted,fontSize=9.sp)
    }
}
@Composable
private fun ScorePill(label:String,mark:String,tint:Color,panel:Color,modifier:Modifier){
    Card(modifier,colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(14.dp)){Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically){Text(mark,color=tint,fontSize=24.sp,fontWeight=FontWeight.Black);Spacer(Modifier.width(8.dp));Text(label,color=Muted,fontSize=9.sp,fontWeight=FontWeight.Bold)}}
}
@Composable
private fun StatsScreen(fg:Color,muted:Color,panel:Color,raised:Color,x:Int,o:Int,draws:Int,games:Int,wins:Int,onReset:()->Unit){
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(13.dp)){
        Heading("YOUR RECORD","Every match moves your record forward.",fg,muted)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){MiniStat("X WINS",x.toString(),Neon,panel,Modifier.weight(1f));MiniStat("O WINS",o.toString(),Amber,panel,Modifier.weight(1f));MiniStat("DRAWS",draws.toString(),Color(0xFF91B8FF),panel,Modifier.weight(1f))}
        BigStat("TOTAL MATCHES",games.toString(),"All completed rounds",panel,fg,muted)
        BigStat("AI WINS",wins.toString(),"Your victories against the computer",panel,fg,muted)
        Card(colors=CardDefaults.cardColors(containerColor=raised),shape=RoundedCornerShape(18.dp)){Column(Modifier.padding(15.dp)){Text("KEEP IMPROVING",color=fg,fontWeight=FontWeight.Bold);Text("Try different strategies and challenge the harder AI level.",color=muted,fontSize=11.sp)}}
        OutlinedButton(onClick=onReset,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(13.dp)){Icon(Icons.Default.DeleteOutline,null);Spacer(Modifier.width(7.dp));Text("Reset all records")}
    }
}
@Composable
private fun AwardsScreen(fg:Color,muted:Color,panel:Color,raised:Color,challenge:Boolean,achievements:Set<String>){
    val awards=listOf(Triple("first_match","First Steps","Complete your first match."),Triple("first_win","AI Challenger","Beat the computer once."),Triple("five_wins","Winning Streak","Win five matches."),Triple("ten_matches","Regular Player","Complete ten matches."),Triple("daily_challenge","Daily Champion","Complete today's challenge."))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Heading("AWARDS & CHALLENGES","Collect achievements as you play.",fg,muted)
        Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(20.dp),elevation=CardDefaults.cardElevation(6.dp)){
            Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Today,null,tint=Amber,modifier=Modifier.size(32.dp));Spacer(Modifier.width(10.dp));Column(Modifier.weight(1f)){Text("DAILY CHALLENGE",color=fg,fontWeight=FontWeight.Black);Text("Win one match against the AI today.",color=muted,fontSize=10.sp);Text("Resets daily • \${LocalDate.now()}",color=muted,fontSize=9.sp)};Text(if(challenge)"DONE ✓" else "OPEN",color=if(challenge)Neon else Amber,fontWeight=FontWeight.Black,fontSize=9.sp)}
        }
        Text("ACHIEVEMENTS",color=muted,fontWeight=FontWeight.Bold,fontSize=10.sp,letterSpacing=1.5.sp)
        awards.forEach{(key,title,detail)->
            val unlocked=key in achievements
            Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()){
                Row(Modifier.padding(13.dp),verticalAlignment=Alignment.CenterVertically){
                    Surface(color=if(unlocked)Amber.copy(alpha=.15f) else raised,shape=CircleShape,modifier=Modifier.size(40.dp)){Box(contentAlignment=Alignment.Center){Icon(if(unlocked)Icons.Default.EmojiEvents else Icons.Default.Lock,null,tint=if(unlocked)Amber else muted)}}
                    Spacer(Modifier.width(11.dp));Column(Modifier.weight(1f)){Text(title,color=fg,fontWeight=FontWeight.Bold);Text(detail,color=muted,fontSize=10.sp)}
                    Text(if(unlocked)"UNLOCKED" else "LOCKED",color=if(unlocked)Neon else muted,fontSize=8.sp,fontWeight=FontWeight.Black)
                }
            }
        }
    }
}
@Composable
private fun HistoryScreen(fg:Color,muted:Color,panel:Color,history:List<String>){
    Column(Modifier.fillMaxSize().padding(18.dp)){
        Heading("MATCH HISTORY","Your latest 30 completed rounds.",fg,muted)
        Spacer(Modifier.height(12.dp))
        if(history.isEmpty())Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Default.History,null,tint=muted,modifier=Modifier.size(45.dp));Spacer(Modifier.height(8.dp));Text("No matches yet",color=fg,fontWeight=FontWeight.Bold);Text("Your results will appear here.",color=muted,fontSize=11.sp)}}
        else LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){items(history){entry->Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){Row(Modifier.padding(13.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.SportsEsports,null,tint=Neon);Spacer(Modifier.width(9.dp));Text(entry,color=fg,fontSize=11.sp,fontWeight=FontWeight.Medium)}}}}
    }
}
@Composable
private fun Heading(title:String,subtitle:String,fg:Color,muted:Color){Column(verticalArrangement=Arrangement.spacedBy(4.dp)){Text(title,color=fg,fontSize=22.sp,fontWeight=FontWeight.Black);Text(subtitle,color=muted,fontSize=11.sp)}}
@Composable
private fun MiniStat(label:String,value:String,tint:Color,panel:Color,modifier:Modifier){
    Card(modifier,colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(15.dp),elevation=CardDefaults.cardElevation(5.dp)){Column(Modifier.fillMaxWidth().padding(vertical=12.dp,horizontal=6.dp),horizontalAlignment=Alignment.CenterHorizontally){Text(value,color=tint,fontSize=21.sp,fontWeight=FontWeight.Black);Text(label,color=Muted,fontSize=8.sp,fontWeight=FontWeight.Bold)}}
}
@Composable
private fun BigStat(title:String,value:String,detail:String,panel:Color,fg:Color,muted:Color){
    Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(18.dp),elevation=CardDefaults.cardElevation(5.dp)){Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(title,color=muted,fontSize=9.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp);Text(detail,color=muted,fontSize=9.sp)};Text(value,color=fg,fontSize=29.sp,fontWeight=FontWeight.Black)}}
}


@Composable
private fun AnimatedLaunchScreen() {
    val motion = rememberInfiniteTransition(label = "xo-launch")
    val pulse by motion.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo-pulse"
    )
    val tilt by motion.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo-tilt"
    )
    Box(
        modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF21123F),Color(0xFF0C1024),Color(0xFF080A16)))
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                    rotationZ = tilt
                }
            ) {
                Text("X", color = Neon, fontSize = 88.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Text("O", color = Amber, fontSize = 88.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "XO ARENA",
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 5.sp
            )
            Spacer(Modifier.height(9.dp))
            Text(
                "THINK FAST  •  PLAY SMART",
                color = Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(34.dp))
            LinearProgressIndicator(
                modifier = Modifier.width(92.dp).height(3.dp),
                color = Neon,
                trackColor = Raised
            )
        }
    }
}
