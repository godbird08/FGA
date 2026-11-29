package io.github.fate_grand_automata.ui.planner

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.Skill
import io.github.fate_grand_automata.scripts.models.WaveTurn

/** Positions are zero-based initial front slots. This is an editable draft, never a start action. */
data class PlannedSkill(val actor: Int,val slot: Int,val target: Int? = null){
    init { require(actor in 0..3 && slot in 1..3 && (target==null||target in 0..2)) }
}
data class PlannedTurn(val wave: Int,val skills: List<PlannedSkill>,val np: Int){
    init { require(wave in 1..3 && np in 0..2) }
}
object PlannedCommand {
    fun encode(turns: List<PlannedTurn>): String {
        require(turns.size in 3..6 && turns.first().wave==1 && turns.last().wave==3)
        require(turns.zipWithNext().all{(a,b)->b.wave in a.wave..a.wave+1})
        val cmd=buildString{
            turns.forEachIndexed{i,turn->
                if(i>0)append(if(turn.wave==turns[i-1].wave)WaveTurn.Turn.code else WaveTurn.Wave.code)
                val used=mutableSetOf<Pair<Int,Int>>()
                turn.skills.forEach{s->
                    require(used.add(s.actor to s.slot)){"Repeated skill in one turn"}
                    append(if(s.actor==3)Skill.Master.list[s.slot-1].autoSkillCode else Skill.Servant.list[s.actor*3+s.slot-1].autoSkillCode)
                    s.target?.let{append(ServantTarget.list[it].autoSkillCode)}
                }
                append(CommandCard.NP.list[turn.np].autoSkillCode)
            }
        }
        require(isValid(cmd))
        return cmd
    }
    fun isValid(command: String): Boolean = runCatching {
        require(command.length in 1..160 && command.all{it in "abcdefghijkl123456,#"})
        val stages=AutoSkillCommand.parse(command).stages
        require(stages.size==3 && stages.sumOf{it.size} in 3..6)
        stages.flatten().forEach{actions->
            val used=mutableSetOf<Skill>()
            require(actions.isNotEmpty())
            val np=actions.last() as? AutoSkillAction.Atk ?: error("Missing NP")
            require(np.nps.size==1 && np.cardsBeforeNP==0)
            actions.dropLast(1).forEach{action->
                when(action){
                    is AutoSkillAction.ServantSkill->require(used.add(action.skill)&&action.targets.size<=1&&action.targets.all{it in ServantTarget.list.take(3)})
                    is AutoSkillAction.MasterSkill->require(used.add(action.skill)&&(action.target==null||action.target in ServantTarget.list.take(3)))
                    else->error("Unsupported action")
                }
            }
        }
        true
    }.getOrDefault(false)
}
