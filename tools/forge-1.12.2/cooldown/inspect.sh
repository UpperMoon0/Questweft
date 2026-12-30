#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
q=disposable/mods/ftb-quests-289412.jar
sha256sum "$q"
for name in quest.Quest quest.QuestData util.ServerQuestData quest.QuestFile quest.reward.Reward; do
    echo "=== $name"
    javap -p -classpath "$q" "com.feed_the_beast.ftbquests.$name" | awk 'tolower($0) ~ /repeat|cooldown|delay|wait/'
done
echo "=== quest.QuestData bytecode"
javap -p -c -classpath "$q" com.feed_the_beast.ftbquests.quest.QuestData | sed -n '/public boolean setRewardClaimed(/,/^$/p' | sed '/^$/d'
echo "=== quest.Quest bytecode"
javap -p -c -classpath "$q" com.feed_the_beast.ftbquests.quest.Quest | sed -n '/public void checkRepeatableQuests(/,/^$/p' | sed '/^$/d'
