package io.github.fate_grand_automata.ui.skill_maker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.Skill
import io.github.fate_grand_automata.ui.icon

/* Fixed rather than filling the column: the column is far taller than it is wide now that only the
 * Attack button is left in it, and a circle that filled the height would crowd the skill buttons. */
private val ATTACK_BUTTON_SIZE = 104.dp

@Composable
fun SkillMakerMain(
    vm: SkillMakerViewModel,
    onCommandSpell: () -> Unit,
    onMasterSkills: () -> Unit,
    onAtk: () -> Unit,
    onSkill: (Skill.Servant) -> Unit,
    onSkillNoTarget: (Skill.Servant) -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val profileStore = remember(context) { VisualProfileStore(context) }
    var profiles by remember(vm.battleConfig.id) { mutableStateOf(profileStore.read(vm.battleConfig.id)) }
    var showProfiles by remember { mutableStateOf(false) }
    var proposal by remember { mutableStateOf<io.github.fate_grand_automata.ui.planner.SlotPlan?>(null) }
    var proposalMissing by remember { mutableStateOf(false) }
    val slotStore = remember(context) { io.github.fate_grand_automata.ui.planner.SlotPlanStore(context) }
    if(proposalMissing) androidx.compose.material3.AlertDialog(onDismissRequest={proposalMissing=false},title={Text("保存済み手順案なし")},confirmButton={androidx.compose.material3.TextButton(onClick={proposalMissing=false}){Text("閉じる")}})
    proposal?.let { plan ->
        val slot=vm.battleConfig.party+1
        var confirmed by remember(plan){mutableStateOf(false)}
        val reviewed=slot in 1..15 && slotStore.reviewed(slot)>0
        val compatible=io.github.fate_grand_automata.ui.planner.PlannedCommand.isValid(plan.command)
        androidx.compose.material3.AlertDialog(onDismissRequest={proposal=null},title={Text("PARTY "+slot+" 戦闘手順案")},text={
            Column(Modifier.padding(4.dp).then(Modifier.verticalScroll(rememberScrollState()))){
                Text("ゲーム内配置と礼装・強化状態の一致を確認してください。試算は実戦保証ではありません。")
                plan.members.forEachIndexed{i,m->Text((i+1).toString()+" "+m.name+" / "+m.ce)}
                plan.steps.forEach{Text(it)}
                if(!reviewed)Text("先にPARTY編成計画で全枠を照合してください。")
                if(!compatible)Text("この計画には対応する編集用コマンドがありません。再計算が必要です。")
                if(reviewed&&compatible){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        androidx.compose.material3.Checkbox(checked=confirmed,onCheckedChange={confirmed=it})
                        Text("現在の編集内容を下書きで置換する")
                    }
                }
            }
        },confirmButton={androidx.compose.material3.TextButton(enabled=reviewed&&compatible&&confirmed,onClick={
            if(slotStore.read(slot)==plan && slotStore.reviewed(slot)>0){vm.loadPlannedCommand(plan.command)}
            proposal=null
        }){Text("編集画面へ反映")}},dismissButton={androidx.compose.material3.TextButton(onClick={proposal=null}){Text("閉じる")}})
    }
    val current by vm.currentIndex
    val swapped = vm.skillCommand.take(current + 1).any { it is SkillMakerEntry.Action && it.action is AutoSkillAction.OrderChange }
    if (showProfiles) VisualProfileDialog(profiles, vm.battleConfig.party, { next -> profileStore.save(vm.battleConfig.id, next); profiles = next; showProfiles = false }, { showProfiles = false })
    Column(
        modifier = Modifier
            .padding(vertical = 16.dp)
            .fillMaxSize()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
        ) {
            val enemyTarget by vm.enemyTarget

            EnemyTarget(
                selected = enemyTarget,
                onSelectedChange = { vm.setEnemyTarget(it) }
            )

            // FGO groups the Command Spell and Master Skill buttons by the battle/turn counter.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val commandSpellRemaining by vm.commandSpellRemaining

                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colorResource(R.color.colorCommandSpell)),
                    onClick = onCommandSpell
                ) {
                    Text(
                        stringResource(R.string.skill_maker_command_spell_button, commandSpellRemaining),
                        textAlign = TextAlign.Center,
                        color = Color.White
                    )
                }

                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colorResource(R.color.colorMasterSkill)),
                    onClick = onMasterSkills
                ) {
                    Text(
                        stringResource(R.string.skill_maker_main_master_skills),
                        textAlign = TextAlign.Center,
                        color = Color.White
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val wave by vm.wave
                Text(stringResource(R.string.skill_maker_main_wave, wave))

                val turn by vm.turn
                Text(stringResource(R.string.skill_maker_main_turn, turn))
            }
        }

        SkillHistory(vm)

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row {
                    val currentIndex by vm.currentIndex

                    ButtonWithIcon(
                        text = R.string.skill_maker_main_delete_selected,
                        icon = icon(Icons.Default.Delete),
                        onClick = { vm.onDeleteSelected() },
                        enabled = currentIndex > 0,
                        modifier = Modifier.padding(end = 5.dp)
                    )

                    ButtonWithIcon(
                        text = R.string.skill_maker_main_clear,
                        icon = icon(R.drawable.ic_clear),
                        onClick = onClear,
                        enabled = vm.skillCommand.size > 1,
                        modifier = Modifier.padding(end = 5.dp)
                    )

                    ButtonWithIcon(
                        text = R.string.skill_maker_atk_done,
                        icon = icon(Icons.Default.Check),
                        onClick = onDone
                    )
                }

                androidx.compose.material3.TextButton(onClick = { showProfiles = true }) { Text("サーヴァント・スキル表示設定") }
                if(vm.battleConfig.party in 0..14) androidx.compose.material3.TextButton(onClick={proposal=runCatching{slotStore.read(vm.battleConfig.party+1)}.getOrNull();proposalMissing=proposal==null}){Text("PARTY手順案を確認・取込")}
                if (swapped) Text("交代後：初期編成の表示を解除（位置で指定）")
                Skills(
                    profiles = if(swapped) emptyList() else profiles,
                    onSkill = onSkill,
                    onSkillNoTarget = onSkillNoTarget
                )
            }

            Column(
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .padding(start = 16.dp)
                    .fillMaxHeight()
            ) {
                Button(
                    shape = CircleShape,
                    onClick = onAtk,
                    colors = ButtonDefaults.buttonColors(containerColor = colorResource(R.color.colorAccent)),
                    modifier = Modifier.size(ATTACK_BUTTON_SIZE)
                ) {
                    Text(
                        stringResource(R.string.skill_maker_main_attack),
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ColumnScope.SkillButtons(
    list: List<Skill.Servant>,
    color: Color,
    onSkill: (Skill.Servant) -> Unit,
    onSkillNoTarget: (Skill.Servant) -> Unit,
    labels: List<String> = emptyList(),
    icons: List<String> = emptyList()
) {
    Row(
        modifier = Modifier.weight(1f, false)
    ) {
        list.mapIndexed { index, skill ->
            SkillButton(
                skill = skill,
                color = color,
                label = labels.getOrNull(index).orEmpty(),
                imageUri = icons.getOrNull(index).orEmpty(),
                onClick = { onSkill(skill) },
                onLongClick = { onSkillNoTarget(skill) }
            )
        }
    }
}

@Composable
fun Skills(
    onSkill: (Skill.Servant) -> Unit,
    onSkillNoTarget: (Skill.Servant) -> Unit,
    profiles: List<VisualProfile> = emptyList()
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Skill.Servant.list.chunked(3)
            .mapIndexed { index, list ->
                val color = when (index) {
                    0 -> R.color.colorServant1
                    1 -> R.color.colorServant2
                    2 -> R.color.colorServant3
                    else -> R.color.colorAccent
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f, false)
                ) {
                    val profile = profiles.getOrNull(index)
                    if (profile != null && profile.name.isNotBlank()) {
                        var showDetails by remember { mutableStateOf(false) }
                        Box(Modifier.clickable { showDetails = true }) { VisualPortrait(profile) }
                        if(showDetails) androidx.compose.material3.AlertDialog(onDismissRequest={showDetails=false},title={Text(profile.name)},text={Column(Modifier.then(Modifier)){profile.skills.forEachIndexed{i,s->Text("S"+(i+1)+" "+s);Text(profile.effects[i].ifBlank{"効果未確認"})};if(profile.npName.isNotBlank()){Text("宝具："+profile.npName);Text(profile.npDetail.ifBlank{"詳細未確認"})}}},confirmButton={androidx.compose.material3.TextButton(onClick={showDetails=false}){Text("閉じる")}})
                        Text(profile.name, modifier = Modifier.clickable { showDetails = true }, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if(profile.detail.isNotBlank()) Text(profile.detail, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, maxLines=1)
                    }
                    SkillButtons(
                        labels = profile?.skills.orEmpty(),
                        icons = profile?.icons.orEmpty(),
                        list = list,
                        color = colorResource(color),
                        onSkill = onSkill,
                        onSkillNoTarget = onSkillNoTarget
                    )

                    Text(stringResource(R.string.skill_maker_main_servant, index + 1))
                }
            }
    }
}

val SkillMakerEntry?.colorRes: Int
    get() {
        val defaultColor = R.color.colorAccent

        return when (this) {
            is SkillMakerEntry.Next -> R.color.colorStageChange

            is SkillMakerEntry.Action -> when (this.action) {
                // Master Skill
                is AutoSkillAction.MasterSkill -> R.color.colorMasterSkill

                // Enemy Target
                is AutoSkillAction.TargetEnemy -> R.color.colorEnemyTarget

                // Servants
                is AutoSkillAction.ServantSkill -> when (this.action.skill.autoSkillCode) {
                    'a', 'b', 'c' -> R.color.colorServant1
                    'd', 'e', 'f' -> R.color.colorServant2
                    'g', 'h', 'i' -> R.color.colorServant3
                    else -> defaultColor
                }
                is AutoSkillAction.CommandSpell -> R.color.colorCommandSpell

                else -> defaultColor
            }

            else -> defaultColor
        }
    }

// TODO: Scroll to latest item in History when new added?
@Composable
fun SkillHistory(vm: SkillMakerViewModel) {
    val currentIndex by vm.currentIndex
    val skillCommand = vm.skillCommand

    LazyRow(
        contentPadding = PaddingValues(16.dp)
    ) {
        items(skillCommand.size) { index ->
            val item = skillCommand.getOrNull(index)
            val isSelected = index == currentIndex

            val shape =
                if (isSelected)
                    RoundedCornerShape(7.dp)
                else RectangleShape

            Box(
                modifier = Modifier
                    .padding(end = 5.dp)
                    .let {
                        if (isSelected) {
                            it.border(
                                2.dp,
                                color = colorResource(android.R.color.darker_gray),
                                shape = shape
                            )
                        } else it
                    }
                    .background(colorResource(item.colorRes), shape)
                    .clickable { vm.setCurrentIndex(index) }
                    .padding(horizontal = 4.dp)
            ) {
                val text =
                    if (item is SkillMakerEntry.Start) ">"
                    else item.toString()

                Text(
                    text,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun EnemyTarget(
    selected: Int?,
    onSelectedChange: (Int) -> Unit
) {
    Row {
        (1..3).map {
            val isSelected = selected == it
            val onClick = { onSelectedChange(it) }

            Row(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .clickable(onClick = onClick),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = onClick
                )

                Text(
                    stringResource(R.string.skill_maker_main_enemy, it),
                    modifier = Modifier
                        .padding(start = 5.dp)
                )
            }
        }
    }
}