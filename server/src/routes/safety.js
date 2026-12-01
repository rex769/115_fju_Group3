import { Router } from 'express';
import { z } from 'zod';
import { query } from '../db.js';
import { validationError } from '../errors.js';
import { parse } from '../validate.js';
import { RULES_VERSION, getHealthProfile, loadDrugLookup } from '../health-data.js';

const router = Router({ mergeParams: true });

export const SAFETY_NOTICE = '未命中規則僅代表本資料庫未發現，不代表完全沒有風險。本資料為示範規則，不能取代醫師或藥師判斷。';

const checkInput = z.object({
  foods: z.array(z.string().trim().min(1, '食材名稱不可空白').max(50, '食材名稱最多 50 字')).min(1, '請至少提供一項食材').max(100),
  dinerIds: z.array(z.number().int().positive()).min(1, '請至少指定一位用餐者').max(20).optional(),
});

router.post('/safety/check', async (req, res) => {
  const input = parse(checkInput, req.body);
  const dinerIds = [...new Set(input.dinerIds ?? [req.user.id])];
  const foods = [...new Set(input.foods)];

  const members = await query(
    `SELECT m.user_id, u.display_name FROM household_members m JOIN users u ON u.id = m.user_id
     WHERE m.household_id = $1 AND m.user_id = ANY($2)`,
    [req.householdId, dinerIds],
  );
  const memberName = new Map(members.rows.map((r) => [r.user_id, r.display_name]));
  const outsiders = dinerIds.filter((d) => !memberName.has(d));
  if (outsiders.length) throw validationError({ dinerIds: `用餐者必須是這個家庭的成員（${outsiders.join(', ')}）` });

  const [groupsRes, rulesRes, condRes, grantsRes, lookup] = await Promise.all([
    query('SELECT code, keywords FROM food_groups'),
    query('SELECT * FROM safety_rules ORDER BY id'),
    query('SELECT code, label FROM conditions'),
    query('SELECT owner_id FROM health_grants WHERE grantee_id = $1 AND owner_id = ANY($2)', [req.user.id, dinerIds]),
    loadDrugLookup(),
  ]);
  const conditionLabel = new Map(condRes.rows.map((r) => [r.code, r.label]));
  const grantedBy = new Set(grantsRes.rows.map((r) => r.owner_id));

  // 食材 → 群組：名稱包含任一關鍵字
  const foodGroups = foods.map((food) => {
    const lower = food.toLowerCase();
    return {
      food,
      groups: new Set(groupsRes.rows.filter((g) => g.keywords.some((k) => lower.includes(k.toLowerCase()))).map((g) => g.code)),
    };
  });

  const diners = [];
  for (const dinerId of dinerIds) {
    const profile = await getHealthProfile({ query }, dinerId, lookup);
    const authorized = dinerId === req.user.id || grantedBy.has(dinerId);

    // 有效成分 → 觸發名稱（使用者輸入的藥名）
    const ingredients = new Map();
    for (const m of profile.medications) if (m.recognized && !ingredients.has(m.ingredient)) ingredients.set(m.ingredient, m.name);
    const conditions = new Set(profile.conditions);

    const warnings = [];
    for (const rule of rulesRes.rows) {
      let trigger = null;
      if (rule.drug_ingredient && ingredients.has(rule.drug_ingredient)) trigger = ingredients.get(rule.drug_ingredient);
      else if (rule.condition_code && conditions.has(rule.condition_code)) trigger = conditionLabel.get(rule.condition_code);
      if (!trigger) continue;
      for (const { food, groups } of foodGroups) {
        if (!groups.has(rule.food_group)) continue;
        warnings.push({
          ruleId: rule.id,
          level: rule.level,
          title: rule.title,
          food,
          trigger,
          description: rule.description,
          advice: rule.advice,
          appliesTo: rule.applies_to,
          source: rule.source,
          sourceUrl: rule.source_url,
          version: rule.version,
          updatedAt: rule.updated_at,
        });
      }
    }

    let profileStatus = 'OK';
    if (profile.updatedAt === null) profileStatus = 'MISSING';
    else if (profile.medications.some((m) => !m.recognized)) profileStatus = 'HAS_UNRECOGNIZED';

    diners.push({
      userId: dinerId,
      displayName: memberName.get(dinerId),
      authorized,
      profileStatus,
      restrictedCount: authorized ? 0 : warnings.length,
      warnings: authorized ? warnings : [],
    });
  }

  res.json({ rulesVersion: RULES_VERSION, checkedAt: new Date(), notice: SAFETY_NOTICE, diners });
});

export default router;
