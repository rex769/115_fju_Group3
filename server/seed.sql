-- 鮮管家 基本資料（啟動時自動套用，可重複執行）
-- 注意：藥食規則為「示範資料」，不能取代醫師或藥師判斷。

-- 1. 藥品：具體藥名 / 別名 → 有效成分（不收錄「降血壓藥」這類類別名稱）
INSERT INTO drugs (name, ingredient, aliases) VALUES
  ('Warfarin',     'warfarin',     ARRAY['華法林', 'Coumadin', '可化凝']),
  ('Simvastatin',  'simvastatin',  ARRAY['Zocor', '素果']),
  ('Atorvastatin', 'atorvastatin', ARRAY['Lipitor', '立普妥']),
  ('Pravastatin',  'pravastatin',  ARRAY['Mevalotin', '美百樂鎮']),
  ('Rosuvastatin', 'rosuvastatin', ARRAY['Crestor', '冠脂妥']),
  ('Nifedipine',   'nifedipine',   ARRAY['Adalat', '冠達悅']),
  ('Amlodipine',   'amlodipine',   ARRAY['Norvasc', '脈優']),
  ('Metformin',    'metformin',    ARRAY['庫魯化'])
ON CONFLICT (name) DO UPDATE SET ingredient = EXCLUDED.ingredient, aliases = EXCLUDED.aliases;

-- 2. 疾病
INSERT INTO conditions (code, label) VALUES
  ('CKD',          '慢性腎臟病'),
  ('DIABETES',     '糖尿病'),
  ('HYPERTENSION', '高血壓')
ON CONFLICT (code) DO UPDATE SET label = EXCLUDED.label;

-- 3. 食物群組（食材名稱包含任一關鍵字即屬於該群組）
--    GRAPEFRUIT 刻意不含 柚子／文旦／柚：柚類品種不同，不能直接套用葡萄柚規則。
INSERT INTO food_groups (code, label, keywords) VALUES
  ('VITK_GREENS',    '高維生素K深綠色蔬菜', ARRAY['菠菜', '地瓜葉', '空心菜', '莧菜', '芥藍', '青江菜', '小白菜', '羽衣甘藍', '青花菜', '綠花椰', '青菜']),
  ('GRAPEFRUIT',     '葡萄柚',             ARRAY['葡萄柚', 'grapefruit']),
  ('STARFRUIT',      '楊桃',               ARRAY['楊桃', 'starfruit']),
  ('RED_YEAST_RICE', '紅麴',               ARRAY['紅麴', 'red yeast rice'])
ON CONFLICT (code) DO UPDATE SET label = EXCLUDED.label, keywords = EXCLUDED.keywords;

-- 4. 藥食／疾病飲食規則（示範資料，rulesVersion 2026.11-demo）
INSERT INTO safety_rules (id, drug_ingredient, condition_code, food_group, level, title, description, advice, applies_to, source, source_url, version, updated_at, demo) VALUES
  ('warfarin-vitk', 'warfarin', NULL, 'VITK_GREENS', 'INTERACTION',
   'Warfarin 與維生素 K',
   '深綠色蔬菜含有較多維生素 K。維生素 K 的攝取量突然改變，可能影響 Warfarin（抗凝血藥）的效果。',
   '不需要禁吃蔬菜。重點是每天的攝取量保持穩定，不要突然大量增加或減少；想調整飲食習慣前，請先詢問抗凝血門診或藥師。',
   '正在服用 Warfarin（華法林、Coumadin、可化凝）的人',
   'NHS – Warfarin', 'https://www.nhs.uk/medicines/warfarin/', '1', '2026-11-20', true),

  ('grapefruit-simvastatin', 'simvastatin', NULL, 'GRAPEFRUIT', 'INTERACTION',
   'Simvastatin 與葡萄柚',
   '葡萄柚與葡萄柚汁可能使 Simvastatin 在血液中的濃度升高，增加肌肉痠痛等副作用的風險。',
   '服藥期間避免食用葡萄柚或飲用葡萄柚汁；其他柑橘類是否需要留意，請詢問醫師或藥師。',
   '正在服用 Simvastatin（Zocor、素果）的人',
   'U.S. FDA – Grapefruit Juice and Some Drugs Don''t Mix', 'https://www.fda.gov/consumers/consumer-updates/grapefruit-juice-and-some-drugs-dont-mix', '1', '2026-11-20', true),

  ('grapefruit-atorvastatin', 'atorvastatin', NULL, 'GRAPEFRUIT', 'INTERACTION',
   'Atorvastatin 與葡萄柚',
   '葡萄柚與葡萄柚汁可能使 Atorvastatin 在血液中的濃度升高，增加肌肉痠痛等副作用的風險。',
   '服藥期間避免大量食用葡萄柚或飲用葡萄柚汁；實際可接受的份量，請詢問醫師或藥師。',
   '正在服用 Atorvastatin（Lipitor、立普妥）的人',
   'U.S. FDA – Grapefruit Juice and Some Drugs Don''t Mix', 'https://www.fda.gov/consumers/consumer-updates/grapefruit-juice-and-some-drugs-dont-mix', '1', '2026-11-20', true),

  ('grapefruit-nifedipine', 'nifedipine', NULL, 'GRAPEFRUIT', 'INTERACTION',
   'Nifedipine 與葡萄柚',
   '葡萄柚與葡萄柚汁可能使 Nifedipine（降血壓藥）在血液中的濃度升高，可能讓血壓降得太低或出現頭暈、心跳加快等副作用。',
   '服藥期間避免食用葡萄柚或飲用葡萄柚汁；其他柑橘類是否需要留意，請詢問醫師或藥師。',
   '正在服用 Nifedipine（Adalat、冠達悅）的人',
   'U.S. FDA – Grapefruit Juice and Some Drugs Don''t Mix', 'https://www.fda.gov/consumers/consumer-updates/grapefruit-juice-and-some-drugs-dont-mix', '1', '2026-11-20', true),

  ('redyeast-statin-simvastatin', 'simvastatin', NULL, 'RED_YEAST_RICE', 'CONSULT',
   '紅麴與降血脂藥（Simvastatin）',
   '部分紅麴產品含有 monacolin K，其化學結構與降血脂藥 lovastatin 相同；與 Statin 類降血脂藥一起使用，可能造成作用重複。各產品的實際含量差異很大。',
   '服用降血脂藥期間，想吃紅麴料理或紅麴保健品前，請先與藥師確認。',
   '正在服用 Simvastatin（Zocor、素果）的人',
   'NCCIH – Red Yeast Rice', 'https://www.nccih.nih.gov/health/red-yeast-rice', '1', '2026-11-20', true),

  ('redyeast-statin-atorvastatin', 'atorvastatin', NULL, 'RED_YEAST_RICE', 'CONSULT',
   '紅麴與降血脂藥（Atorvastatin）',
   '部分紅麴產品含有 monacolin K，其化學結構與降血脂藥 lovastatin 相同；與 Statin 類降血脂藥一起使用，可能造成作用重複。各產品的實際含量差異很大。',
   '服用降血脂藥期間，想吃紅麴料理或紅麴保健品前，請先與藥師確認。',
   '正在服用 Atorvastatin（Lipitor、立普妥）的人',
   'NCCIH – Red Yeast Rice', 'https://www.nccih.nih.gov/health/red-yeast-rice', '1', '2026-11-20', true),

  ('redyeast-statin-pravastatin', 'pravastatin', NULL, 'RED_YEAST_RICE', 'CONSULT',
   '紅麴與降血脂藥（Pravastatin）',
   '部分紅麴產品含有 monacolin K，其化學結構與降血脂藥 lovastatin 相同；與 Statin 類降血脂藥一起使用，可能造成作用重複。各產品的實際含量差異很大。',
   '服用降血脂藥期間，想吃紅麴料理或紅麴保健品前，請先與藥師確認。',
   '正在服用 Pravastatin（Mevalotin、美百樂鎮）的人',
   'NCCIH – Red Yeast Rice', 'https://www.nccih.nih.gov/health/red-yeast-rice', '1', '2026-11-20', true),

  ('redyeast-statin-rosuvastatin', 'rosuvastatin', NULL, 'RED_YEAST_RICE', 'CONSULT',
   '紅麴與降血脂藥（Rosuvastatin）',
   '部分紅麴產品含有 monacolin K，其化學結構與降血脂藥 lovastatin 相同；與 Statin 類降血脂藥一起使用，可能造成作用重複。各產品的實際含量差異很大。',
   '服用降血脂藥期間，想吃紅麴料理或紅麴保健品前，請先與藥師確認。',
   '正在服用 Rosuvastatin（Crestor、冠脂妥）的人',
   'NCCIH – Red Yeast Rice', 'https://www.nccih.nih.gov/health/red-yeast-rice', '1', '2026-11-20', true),

  ('ckd-starfruit', NULL, 'CKD', 'STARFRUIT', 'DISEASE',
   '慢性腎臟病與楊桃',
   '楊桃含有對腎臟病患者有害的神經毒素。腎功能不佳時無法有效排出，可能引起打嗝不止、意識混亂、抽搐等症狀。這是疾病相關的飲食限制，不是藥物交互作用。',
   '慢性腎臟病患者應避免食用楊桃及楊桃汁；若已誤食並出現不適，請盡快就醫。',
   '患有慢性腎臟病（CKD）的人',
   'National Kidney Foundation – Why You Should Avoid Eating Starfruit', 'https://www.kidney.org/kidney-topics/why-you-should-avoid-eating-starfruit', '1', '2026-11-20', true)
ON CONFLICT (id) DO UPDATE SET
  drug_ingredient = EXCLUDED.drug_ingredient, condition_code = EXCLUDED.condition_code,
  food_group = EXCLUDED.food_group, level = EXCLUDED.level, title = EXCLUDED.title,
  description = EXCLUDED.description, advice = EXCLUDED.advice, applies_to = EXCLUDED.applies_to,
  source = EXCLUDED.source, source_url = EXCLUDED.source_url, version = EXCLUDED.version,
  updated_at = EXCLUDED.updated_at, demo = EXCLUDED.demo;

-- 5. 食譜：適合長輩家庭的台灣家常菜。tags 只在食材能支持時才標示，basis 為具體依據。
INSERT INTO recipes (slug, title, description, category, minutes, ingredients, steps, tags) VALUES
  ('milk-steamed-egg', '鮮奶滑嫩蒸蛋', '用電鍋就能做的軟嫩蒸蛋，鮮乳讓口感更滑順，適合當早餐或配粥。', '蛋類料理', 20,
   '[{"name":"雞蛋","amount":"2顆","keywords":["雞蛋","蛋"],"optional":false},
     {"name":"鮮乳","amount":"120毫升","keywords":["鮮乳","牛奶","鮮奶"],"optional":false},
     {"name":"鹽","amount":"少許","keywords":["鹽"],"optional":true}]',
   '["雞蛋打散，加入鮮乳與少許鹽拌勻。","蛋液用濾網過篩，撈掉表面泡泡。","碗口蓋上盤子，放進電鍋，外鍋加半杯水。","蒸到開關跳起後再燜 2 分鐘即可取出。"]',
   '[{"label":"軟質易咀嚼","basis":"蛋液加鮮乳蒸製，質地軟嫩，不需用力咀嚼"},
     {"label":"高蛋白質","basis":"雞蛋與鮮乳都是優質蛋白質來源"}]'),

  ('tomato-tofu-egg-soup', '番茄豆腐蛋花湯', '番茄的自然酸甜搭配豆腐與蛋花，清爽好入口。', '湯品', 15,
   '[{"name":"番茄","amount":"1顆","keywords":["番茄","牛番茄","小番茄"],"optional":false},
     {"name":"豆腐","amount":"半盒","keywords":["豆腐","嫩豆腐","板豆腐"],"optional":false},
     {"name":"雞蛋","amount":"1顆","keywords":["雞蛋","蛋"],"optional":false},
     {"name":"青蔥","amount":"1根","keywords":["蔥","青蔥"],"optional":true}]',
   '["番茄切小塊，豆腐切丁。","鍋中加水煮滾，放入番茄煮 5 分鐘到軟。","加入豆腐丁再煮 2 分鐘。","蛋打散，轉小火沿鍋邊慢慢倒入成蛋花，加少許鹽調味。","起鍋前撒上蔥花（可省略）。"]',
   '[{"label":"好消化","basis":"豆腐與蛋花煮成湯，口感軟、容易消化"},
     {"label":"低鈉清淡","basis":"以番茄的自然酸甜調味，只需少量鹽"}]'),

  ('spinach-tofu-soup', '菠菜豆腐羹', '菠菜切碎與嫩豆腐一起煮成羹，好吞嚥又能吃到青菜。', '湯品', 20,
   '[{"name":"菠菜","amount":"1把","keywords":["菠菜"],"optional":false},
     {"name":"嫩豆腐","amount":"1盒","keywords":["豆腐","嫩豆腐"],"optional":false},
     {"name":"太白粉","amount":"1大匙","keywords":["太白粉"],"optional":false},
     {"name":"薑絲","amount":"少許","keywords":["薑"],"optional":true}]',
   '["菠菜洗淨切碎，嫩豆腐切小丁。","鍋中加水與薑絲煮滾，放入豆腐丁煮 3 分鐘。","加入菠菜碎煮到軟。","太白粉加少量水調勻，慢慢倒入勾芡，加少許鹽調味。"]',
   '[{"label":"軟質易咀嚼","basis":"菠菜切碎並與嫩豆腐勾芡煮軟，不需用力咀嚼"},
     {"label":"好消化","basis":"羹湯形式，豆腐質地細軟，容易吞嚥與消化"}]'),

  ('grapefruit-yogurt-salad', '葡萄柚優格水果杯', '葡萄柚果肉搭配原味優格與蘋果丁，酸甜清爽的飯後點心。', '點心', 10,
   '[{"name":"葡萄柚","amount":"半顆","keywords":["葡萄柚"],"optional":false},
     {"name":"原味優格","amount":"1杯","keywords":["優格","優酪乳"],"optional":false},
     {"name":"蘋果","amount":"半顆","keywords":["蘋果"],"optional":true}]',
   '["葡萄柚去皮去膜，取出果肉。","蘋果去皮切小丁（可省略）。","杯中先放優格，再鋪上葡萄柚果肉與蘋果丁即可。"]',
   '[{"label":"低鈉清淡","basis":"不需加鹽，以水果與原味優格本身的風味調味"}]'),

  ('starfruit-apple-plate', '楊桃蘋果鮮果盤', '當季楊桃切成星星片，搭配蘋果片，簡單的水果點心。', '點心', 10,
   '[{"name":"楊桃","amount":"1顆","keywords":["楊桃"],"optional":false},
     {"name":"蘋果","amount":"1顆","keywords":["蘋果"],"optional":false}]',
   '["楊桃洗淨，切除邊緣硬稜後橫切成星星片。","蘋果去皮去核，切成薄片。","擺盤後盡快食用，避免蘋果氧化變色。"]',
   '[{"label":"低鈉清淡","basis":"直接食用新鮮水果，未添加鹽或醬料"}]'),

  ('red-yeast-steamed-chicken', '紅麴蒸雞腿肉', '紅麴醬醃過的雞腿肉用電鍋蒸熟，顏色紅潤、香氣十足。', '肉類料理', 30,
   '[{"name":"去骨雞腿肉","amount":"300公克","keywords":["雞肉","雞腿","雞腿肉"],"optional":false},
     {"name":"紅麴醬","amount":"1大匙","keywords":["紅麴"],"optional":false},
     {"name":"薑片","amount":"3片","keywords":["薑"],"optional":true}]',
   '["雞腿肉切成一口大小。","加入紅麴醬與薑片拌勻，醃 15 分鐘。","放入電鍋，外鍋加一杯水蒸熟。","開關跳起後燜 5 分鐘再取出。"]',
   '[{"label":"高蛋白質","basis":"以雞腿肉為主要食材，提供優質蛋白質"}]'),

  ('sweet-potato-porridge', '地瓜稀飯', '地瓜與白米熬成稀飯，自然香甜，是台灣家常的暖胃早餐。', '主食', 40,
   '[{"name":"地瓜","amount":"1條","keywords":["地瓜","番薯"],"optional":false},
     {"name":"白米","amount":"半杯","keywords":["白米","米"],"optional":false}]',
   '["白米洗淨，地瓜去皮切小塊。","鍋中放入白米、地瓜與 6 杯水。","大火煮滾後轉小火，偶爾攪拌避免黏鍋。","熬煮約 30 分鐘到米粒與地瓜軟爛即可。"]',
   '[{"label":"軟質易咀嚼","basis":"米粒與地瓜熬煮到軟爛，不需用力咀嚼"},
     {"label":"好消化","basis":"稀飯含水量高、質地軟，容易吞嚥與消化"}]'),

  ('pumpkin-milk-soup', '南瓜鮮奶濃湯', '南瓜煮軟後與鮮乳打成濃湯，香甜滑順。', '湯品', 30,
   '[{"name":"南瓜","amount":"300公克","keywords":["南瓜"],"optional":false},
     {"name":"鮮乳","amount":"200毫升","keywords":["鮮乳","牛奶","鮮奶"],"optional":false},
     {"name":"洋蔥","amount":"半顆","keywords":["洋蔥"],"optional":true}]',
   '["南瓜去皮去籽切塊，洋蔥切絲（可省略）。","鍋中少許油炒香洋蔥，加入南瓜與一杯水煮 15 分鐘到軟。","稍微放涼後用果汁機打成泥。","倒回鍋中加入鮮乳，小火加熱並加少許鹽調味，不要煮滾。"]',
   '[{"label":"軟質易咀嚼","basis":"南瓜煮軟後打成泥，呈濃湯狀，不需咀嚼"}]'),

  ('ginger-steamed-fish', '薑絲清蒸魚片', '魚片鋪上薑絲清蒸，保留魚肉鮮甜，做法簡單。', '海鮮料理', 20,
   '[{"name":"魚片","amount":"1片（約200公克）","keywords":["魚","魚片","鱈魚","鯛魚","鱸魚"],"optional":false},
     {"name":"薑絲","amount":"1小把","keywords":["薑"],"optional":false},
     {"name":"醬油","amount":"1小匙","keywords":["醬油"],"optional":false},
     {"name":"青蔥","amount":"1根","keywords":["蔥","青蔥"],"optional":true}]',
   '["魚片洗淨擦乾，放在盤中。","鋪上薑絲，淋上醬油。","放入電鍋，外鍋加半杯水蒸熟。","取出後撒上蔥絲（可省略）。"]',
   '[{"label":"高蛋白質","basis":"魚肉為優質蛋白質來源"},
     {"label":"軟質易咀嚼","basis":"清蒸魚肉質地細嫩，容易用筷子分開"},
     {"label":"低鈉清淡","basis":"以薑絲與清蒸保留原味，只用 1 小匙醬油"}]'),

  ('french-toast', '鮮奶法式吐司', '吐司吸飽蛋奶液後煎到金黃，外香內軟。', '早餐', 15,
   '[{"name":"吐司","amount":"2片","keywords":["吐司","土司"],"optional":false},
     {"name":"雞蛋","amount":"1顆","keywords":["雞蛋","蛋"],"optional":false},
     {"name":"鮮乳","amount":"50毫升","keywords":["鮮乳","牛奶","鮮奶"],"optional":false},
     {"name":"起司片","amount":"1片","keywords":["起司","乳酪"],"optional":true}]',
   '["雞蛋打散，加入鮮乳拌勻成蛋奶液。","吐司切成四塊，兩面都沾滿蛋奶液。","平底鍋抹少許油，小火將吐司兩面煎到金黃。","喜歡的話可夾入起司片，蓋鍋燜 1 分鐘讓起司融化。"]',
   '[{"label":"軟質易咀嚼","basis":"吐司吸收蛋奶液後小火煎製，口感柔軟"}]'),

  ('minced-pork-steamed-tofu', '肉末蒸豆腐', '嫩豆腐鋪上調味絞肉一起蒸，軟嫩下飯。', '肉類料理', 25,
   '[{"name":"嫩豆腐","amount":"1盒","keywords":["豆腐","嫩豆腐"],"optional":false},
     {"name":"豬絞肉","amount":"100公克","keywords":["豬肉","豬絞肉","絞肉"],"optional":false},
     {"name":"醬油","amount":"1小匙","keywords":["醬油"],"optional":false},
     {"name":"青蔥","amount":"1根","keywords":["蔥","青蔥"],"optional":true}]',
   '["嫩豆腐切厚片，排在深盤中。","豬絞肉加醬油與少許水拌勻。","把絞肉鋪在豆腐上。","放入電鍋，外鍋加一杯水蒸熟，起鍋撒上蔥花（可省略）。"]',
   '[{"label":"軟質易咀嚼","basis":"嫩豆腐與絞肉蒸製，口感軟嫩"},
     {"label":"高蛋白質","basis":"豆腐與豬肉都含有豐富蛋白質"}]'),

  ('tomato-scrambled-egg', '番茄炒蛋', '最經典的家常菜，酸甜滑嫩，配飯配麵都適合。', '蛋類料理', 15,
   '[{"name":"番茄","amount":"2顆","keywords":["番茄","牛番茄"],"optional":false},
     {"name":"雞蛋","amount":"3顆","keywords":["雞蛋","蛋"],"optional":false},
     {"name":"青蔥","amount":"1根","keywords":["蔥","青蔥"],"optional":true}]',
   '["番茄切塊，雞蛋打散。","熱鍋加油，倒入蛋液炒到半熟先盛起。","同一鍋炒番茄，加少許水煮到出汁變軟。","倒回炒蛋拌勻，加少許鹽調味，撒上蔥花（可省略）。"]',
   '[{"label":"高蛋白質","basis":"使用 3 顆雞蛋，提供優質蛋白質"},
     {"label":"軟質易咀嚼","basis":"番茄炒到軟爛出汁，炒蛋保持滑嫩"}]'),

  ('garlic-blanched-greens', '蒜香燙青菜', '當季青菜燙熟後淋上蒜油，簡單又能吃到蔬菜。', '蔬菜料理', 10,
   '[{"name":"青菜","amount":"1把","keywords":["青菜","小白菜","青江菜","地瓜葉","菠菜","空心菜"],"optional":false},
     {"name":"蒜頭","amount":"2瓣","keywords":["蒜","蒜頭"],"optional":true}]',
   '["青菜洗淨切段。","鍋中水煮滾，放入青菜燙 1 到 2 分鐘撈起。","蒜頭切末，用少許油小火炒香。","把蒜油淋在青菜上，加少許鹽即可。"]',
   '[{"label":"控糖高纖","basis":"以葉菜類為主，富含膳食纖維且醣類含量低"},
     {"label":"低鈉清淡","basis":"以蒜油提香，只需少許鹽"}]')
ON CONFLICT (slug) DO UPDATE SET
  title = EXCLUDED.title, description = EXCLUDED.description, category = EXCLUDED.category,
  minutes = EXCLUDED.minutes, ingredients = EXCLUDED.ingredients, steps = EXCLUDED.steps, tags = EXCLUDED.tags;
