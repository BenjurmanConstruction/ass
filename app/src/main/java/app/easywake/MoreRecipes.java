package app.easywake;

/**
 * The recipes added after the first fourteen dinners: steamed vegetables timed to keep
 * what is good in them, sauces for them, and more quick meals. Each row is a section, a
 * name, a time line, the ingredients and the steps; the last two are split on '|'.
 */
final class MoreRecipes {
    private MoreRecipes() {}

    static final String STEAM = "Steamed vegetables", SAUCE = "Sauces for vegetables",
            MEALS = "More meals", DINNERS = "Dinners";

    /** Shown above the steamed vegetables. */
    static final String STEAM_NOTE = "The rules that matter:\n"
            + "• Water at a full boil before the vegetables go in, about an inch deep, "
            + "below the basket. Lid on. Start the timer when the lid goes on.\n"
            + "• Broccoli, cauliflower, kale, cabbage, Brussels sprouts and bok choy make "
            + "their most useful compound (sulforaphane) with an enzyme that heat destroys. "
            + "Two ways to keep it: chop them and leave them about 40 minutes before "
            + "cooking, so the enzyme has done its work first, and steam short, under 5 "
            + "minutes. Boiling and long microwaving wreck it fastest.\n"
            + "• Frozen ones were blanched at the factory, so the enzyme is already gone. "
            + "A pinch of mustard powder on the cooked vegetable puts a working enzyme "
            + "back. Same trick if you had no time to rest fresh ones.\n"
            + "• Garlic works the same way: crush it, leave it 10 minutes, add it at the "
            + "end.\n"
            + "• Pull them when the color turns bright and a knife meets a little "
            + "resistance. They keep cooking on the plate. Dull olive green means too "
            + "long.\n"
            + "• Carrots, sweet potatoes and spinach are different: cooking makes more of "
            + "their vitamin A available, and a little oil or butter helps you absorb it.";

    static final String[][] ALL = {
            // ------------------------------------------------ steamed vegetables
            {STEAM, "Broccoli, chop and rest", "40 minute rest, 3 to 4 minutes steaming  •  serves 2 to 3",
                    "1 large head broccoli|1 tbsp olive oil|Half a lemon|Salt|Pinch of "
                            + "mustard powder (only if you skip the rest)",
                    "Cut the florets small, about 1 inch, and slice the peeled stalk into "
                            + "thin coins. Smaller cuts break more cells, which is what "
                            + "starts the enzyme working.|Leave them on the board for 40 "
                            + "minutes. Do not rinse them after cutting.|Bring an inch of "
                            + "water to a full boil under the basket.|Add the broccoli, lid "
                            + "on, and steam 3 minutes for crisp, 4 for tender. Do not go "
                            + "past 5.|It is done when it turns bright green and a knife "
                            + "goes into a stalk with a little push.|Tip it straight onto "
                            + "a plate so it stops cooking. Oil, lemon, salt."},
            {STEAM, "Cauliflower with lemon and pepper", "40 minute rest, 5 minutes steaming  •  serves 3",
                    "1 small head cauliflower|1 tbsp butter or olive oil|Lemon juice|Salt "
                            + "and black pepper|Quarter tsp mustard powder",
                    "Cut into small florets, no bigger than a walnut, and rest 40 "
                            + "minutes.|Steam 5 minutes over boiling water with the lid on. "
                            + "A knife should slide in but the floret should hold its "
                            + "shape.|Toss with the butter, lemon, salt and pepper.|"
                            + "Cauliflower needs a little longer than broccoli, so stir in "
                            + "the mustard powder at the end as a backup for the enzyme."},
            {STEAM, "Garlic kale", "40 minute rest, 3 minutes steaming  •  serves 2",
                    "1 bunch kale|2 garlic cloves|1 tbsp olive oil|1 tsp vinegar or lemon "
                            + "juice|Salt",
                    "Strip the leaves off the stems and slice them into ribbons. Rest 40 "
                            + "minutes.|Crush or mince the garlic and leave it 10 minutes "
                            + "in a bowl with the oil.|Steam the kale 3 minutes, until it "
                            + "is dark, glossy and just wilted.|Toss in the bowl with the "
                            + "raw garlic oil, vinegar and salt. The heat of the kale takes "
                            + "the edge off the garlic without cooking it."},
            {STEAM, "Cabbage with butter and caraway", "40 minute rest, 4 minutes steaming  •  serves 4",
                    "Half a green cabbage|1 tbsp butter|Half tsp caraway or celery seed "
                            + "(optional)|Salt and pepper",
                    "Shred the cabbage about a quarter inch thick. Rest 40 minutes.|Steam "
                            + "4 minutes. It should bend but still have a bite.|Toss with "
                            + "butter, seeds, salt and pepper.|Cabbage steamed past 6 or 7 "
                            + "minutes is where the sulfur smell comes from, so pull it "
                            + "early."},
            {STEAM, "Brussels sprouts with mustard", "40 minute rest, 5 to 6 minutes steaming  •  serves 3",
                    "1 lb Brussels sprouts|1 tbsp olive oil|1 tsp grainy or Dijon mustard|"
                            + "1 tsp honey|Salt",
                    "Trim the ends and cut each sprout in half, big ones in quarters. Rest "
                            + "40 minutes.|Steam 5 minutes for small, 6 for large. Bright "
                            + "green, knife goes in with a push.|Stir the oil, mustard, "
                            + "honey and salt together and toss the sprouts in it.|The "
                            + "mustard is not just flavor: it carries the same enzyme, so "
                            + "it covers for what the longer steaming cost."},
            {STEAM, "Bok choy with ginger and soy", "20 minute rest, 2 to 3 minutes steaming  •  serves 2",
                    "4 baby bok choy|1 tsp grated ginger|1 tbsp soy sauce|1 tsp sesame "
                            + "oil",
                    "Halve the bok choy lengthwise and rinse the grit out of the base. Rest "
                            + "20 minutes or more.|Steam 2 minutes for small, 3 for large. "
                            + "The stems should stay crisp and white.|Mix the ginger, soy "
                            + "and sesame oil and spoon it over."},
            {STEAM, "Green beans with rested garlic", "5 minutes  •  serves 3",
                    "12 oz green beans, ends trimmed|1 garlic clove|1 tbsp butter or olive "
                            + "oil|Salt|Squeeze of lemon",
                    "Crush the garlic first and let it sit 10 minutes.|Steam the beans 4 to "
                            + "5 minutes. They should be bright green and squeak a little "
                            + "when you bite one.|Toss with the butter, garlic, salt and "
                            + "lemon off the heat."},
            {STEAM, "Asparagus", "3 to 4 minutes  •  serves 2",
                    "1 bunch asparagus|1 tsp olive oil or butter|Salt|Lemon",
                    "Bend each spear near the bottom and let the woody end snap off.|Steam "
                            + "pencil-thin spears 2 to 3 minutes, thick ones 4.|Done when "
                            + "a spear held by the end just starts to droop.|Oil, salt, "
                            + "lemon."},
            {STEAM, "Carrots with butter and honey", "7 to 8 minutes  •  serves 3",
                    "4 carrots|1 tbsp butter|1 tsp honey|Salt|Parsley or dill (optional)",
                    "Slice into coins a quarter inch thick so they cook evenly.|Steam 7 to "
                            + "8 minutes, until a knife goes through easily.|Toss with "
                            + "butter, honey and salt.|Carrots are the opposite of "
                            + "broccoli: cooking them through, with a little fat, lets you "
                            + "absorb more of what is in them."},
            {STEAM, "Spinach, barely wilted", "1 to 2 minutes  •  serves 2",
                    "1 large bag (10 oz) spinach|1 tsp olive oil or butter|Salt|Squeeze of "
                            + "lemon",
                    "Pile the spinach in the basket. It looks like too much. It is not.|"
                            + "Steam 1 minute, turn it over with tongs, and give it up to 1 "
                            + "minute more.|Stop as soon as it collapses and is still "
                            + "bright green.|Press out the water with the back of a spoon, "
                            + "then oil, salt and lemon."},
            {STEAM, "Zucchini with parmesan", "3 to 4 minutes  •  serves 2",
                    "2 zucchini|1 tsp olive oil|Salt and pepper|Grated parmesan",
                    "Slice into half-inch rounds. Thinner ones go to mush.|Steam 3 to 4 "
                            + "minutes, until the edges turn see-through but the middle is "
                            + "still firm.|Drain well, then oil, salt, pepper and "
                            + "parmesan."},
            {STEAM, "Sweet potato cubes", "12 to 14 minutes  •  serves 3",
                    "2 sweet potatoes|1 tbsp butter|Salt|Pinch of cinnamon or chili "
                            + "powder",
                    "Peel and cut into 1-inch cubes.|Steam 12 to 14 minutes, until a fork "
                            + "goes through with no push. Check the water has not boiled "
                            + "dry at the halfway point.|Toss with butter, salt and the "
                            + "spice, or mash them."},
            {STEAM, "Whole steamer basket, staggered", "15 minutes  •  serves 4",
                    "2 carrots, in coins|2 cups broccoli florets (chopped and rested 40 "
                            + "minutes)|1 zucchini, in half-inch rounds|2 handfuls "
                            + "spinach|Any sauce from the sauces section",
                    "Everything goes into the same basket at different times, so each one "
                            + "finishes right.|Minute 0: carrots in, lid on.|Minute 4: add "
                            + "the zucchini.|Minute 5: add the broccoli.|Minute 8: add the "
                            + "spinach on top.|Minute 9: everything out onto a plate, and "
                            + "sauce it."},
            {STEAM, "Frozen broccoli, done right", "5 minutes  •  serves 2",
                    "12 oz frozen broccoli florets|Quarter tsp mustard powder|1 tbsp "
                            + "butter or olive oil|Salt",
                    "Steam straight from frozen, 4 to 5 minutes, until hot through and "
                            + "bright green.|Shake off the water and toss with the butter "
                            + "and salt.|Sprinkle the mustard powder over and stir. Frozen "
                            + "broccoli has lost its enzyme; the mustard brings one back. "
                            + "You will not taste a quarter teaspoon."},
            // ------------------------------------------------ sauces
            {SAUCE, "Lemon garlic oil", "2 minutes, plus 10 for the garlic  •  enough for 4",
                    "1 garlic clove|3 tbsp olive oil|Juice of half a lemon|Quarter tsp "
                            + "salt|Pinch of red pepper flakes",
                    "Mince the garlic and leave it 10 minutes.|Stir everything together.|"
                            + "Spoon over any steamed vegetable while it is hot."},
            {SAUCE, "Sesame soy", "2 minutes  •  enough for 4",
                    "2 tbsp soy sauce|1 tbsp rice vinegar or lime juice|2 tsp sesame oil|"
                            + "1 tsp honey|1 tsp grated ginger|Sesame seeds",
                    "Whisk it all together.|Best on bok choy, broccoli, green beans and "
                            + "spinach."},
            {SAUCE, "Mustard vinaigrette", "2 minutes  •  enough for 4",
                    "1 tbsp Dijon or grainy mustard|1 tbsp vinegar|3 tbsp olive oil|1 tsp "
                            + "honey|Salt and pepper",
                    "Shake everything in a jar until it thickens.|Made for broccoli, "
                            + "cauliflower, cabbage and Brussels sprouts."},
            {SAUCE, "Yogurt herb sauce", "3 minutes  •  enough for 4",
                    "Half cup plain yogurt|1 tbsp lemon juice|1 tbsp chopped dill, parsley "
                            + "or chives|Half a garlic clove, grated|Salt",
                    "Stir together and taste for salt.|Good cold on carrots, zucchini, "
                            + "asparagus and sweet potatoes."},
            // ------------------------------------------------ more meals
            {MEALS, "Beef and broccoli", "25 minutes  •  serves 4",
                    "1 lb flank or sirloin steak, sliced thin across the grain|4 cups "
                            + "broccoli florets|3 tbsp soy sauce|1 tbsp brown sugar|2 "
                            + "garlic cloves, minced|1 tsp grated ginger|1 tbsp cornstarch "
                            + "in 3 tbsp water|2 tbsp oil|Cooked rice",
                    "Steam the broccoli 3 minutes and set it aside.|Heat the oil in a large "
                            + "pan on high. Sear the beef in one layer, 1 minute a side.|"
                            + "Add the garlic and ginger for 30 seconds.|Pour in the soy, "
                            + "sugar and cornstarch water. Stir until glossy, about 1 "
                            + "minute.|Fold the broccoli in off the heat. Serve on rice."},
            {MEALS, "Sheet-pan chicken fajitas", "30 minutes  •  serves 4",
                    "1.5 lb chicken breast, in strips|3 bell peppers, sliced|1 onion, "
                            + "sliced|2 tbsp oil|1 tbsp chili powder|1 tsp cumin|1 tsp "
                            + "salt|8 tortillas|Lime, salsa, sour cream",
                    "Heat the oven to 425°F.|Toss the chicken, peppers and onion on a "
                            + "baking sheet with the oil and spices. Spread out flat.|Roast "
                            + "20 minutes, stirring once, until the chicken is cooked "
                            + "through (165°F) and the edges brown.|Squeeze lime over and "
                            + "serve in warm tortillas."},
            {MEALS, "Baked chicken breast that stays juicy", "30 minutes  •  serves 4",
                    "4 chicken breasts|1 tbsp olive oil|1 tsp salt|1 tsp paprika|Half tsp "
                            + "garlic powder|Pepper",
                    "Heat the oven to 425°F. Pound the thick end of each breast so it is "
                            + "the same thickness all over.|Rub with oil and the "
                            + "seasonings.|Bake 18 to 22 minutes, to 165°F in the thickest "
                            + "part.|Cover loosely and rest 5 minutes before slicing. The "
                            + "rest is what keeps the juice in."},
            {MEALS, "Turkey meatballs", "30 minutes  •  serves 4",
                    "1 lb ground turkey|Half cup breadcrumbs|1 egg|Quarter cup grated "
                            + "parmesan|1 garlic clove, minced|1 tsp salt|1 tsp Italian "
                            + "seasoning|1 jar pasta sauce",
                    "Heat the oven to 400°F.|Mix everything except the sauce with your "
                            + "hands until it just holds together.|Roll into about 16 "
                            + "balls and set on an oiled baking sheet.|Bake 18 minutes, "
                            + "to 165°F.|Warm the sauce in a pan and turn the meatballs "
                            + "in it. Serve on pasta, rice or in rolls."},
            {MEALS, "Chicken noodle soup", "35 minutes  •  serves 4 to 6",
                    "1 lb chicken thighs or breast|8 cups chicken broth|2 carrots, sliced|"
                            + "2 celery stalks, sliced|1 onion, chopped|2 cups egg "
                            + "noodles|1 tbsp oil|Salt, pepper, parsley",
                    "Soften the onion, carrots and celery in the oil for 5 minutes in a "
                            + "large pot.|Add the broth and the whole chicken pieces. "
                            + "Simmer 15 minutes, until the chicken is cooked through.|"
                            + "Lift the chicken out, shred it with two forks, and put it "
                            + "back.|Add the noodles and cook 6 to 8 minutes. Salt and "
                            + "pepper to taste."},
            {MEALS, "Black bean rice bowls", "15 minutes  •  serves 2",
                    "2 cups cooked rice|1 can (15 oz) black beans, drained|1 cup corn|Half "
                            + "tsp cumin|Salsa|1 avocado|Shredded cheese|Lime",
                    "Warm the beans and corn in a pan with the cumin and a pinch of "
                            + "salt, 4 minutes.|Spoon over the rice.|Top with salsa, "
                            + "avocado, cheese and a squeeze of lime."},
            {MEALS, "Pan-seared steak", "15 minutes, plus resting  •  serves 2",
                    "2 steaks, about 1 inch thick (ribeye, strip or sirloin)|1 tbsp oil|1 "
                            + "tbsp butter|2 garlic cloves, smashed|Salt and pepper",
                    "Take the steaks out 20 minutes ahead. Pat them very dry and salt "
                            + "both sides well.|Heat a heavy pan on high until the oil "
                            + "just starts to smoke.|Sear 3 to 4 minutes a side for "
                            + "medium-rare (130°F), 5 for medium (140°F). Do not move "
                            + "them while they sear.|Last minute: add the butter and "
                            + "garlic and spoon it over.|Rest 5 minutes before cutting."},
            {MEALS, "Slow oven pulled pork", "4 hours, almost all hands-off  •  serves 8",
                    "3 to 4 lb pork shoulder|2 tbsp brown sugar|1 tbsp paprika|2 tsp salt|"
                            + "1 tsp garlic powder|1 tsp pepper|1 cup barbecue sauce|"
                            + "Buns",
                    "Heat the oven to 300°F. Rub the pork all over with the sugar and "
                            + "spices.|Put it in a heavy pot with half a cup of water. "
                            + "Lid on.|Cook 3.5 to 4 hours, until it pulls apart with a "
                            + "fork (about 200°F inside).|Shred it in the pot, stir in "
                            + "the sauce, and pile onto buns."},
            {MEALS, "Tuna melts", "10 minutes  •  serves 2",
                    "2 cans tuna, drained|2 tbsp mayonnaise|1 celery stalk or pickle, "
                            + "chopped|4 slices bread|4 slices cheese|Butter",
                    "Mix the tuna, mayonnaise and celery with a pinch of salt and "
                            + "pepper.|Build sandwiches with cheese on both sides of the "
                            + "tuna.|Butter the outsides and cook in a pan on medium, 3 "
                            + "minutes a side, until golden and melted."},
            {MEALS, "Soft scrambled eggs", "5 minutes  •  serves 1 to 2",
                    "3 eggs|1 tbsp butter|Pinch of salt|Toast",
                    "Beat the eggs with the salt.|Melt the butter in a nonstick pan on "
                            + "medium-low.|Pour in the eggs and stir slowly with a "
                            + "spatula, scraping the bottom, about 2 minutes.|Take them "
                            + "off while they still look a little wet. They finish on "
                            + "the plate."},
            {MEALS, "Breakfast burritos (freezer-friendly)", "20 minutes  •  makes 6",
                    "8 eggs|Half lb breakfast sausage or bacon|1 cup shredded cheese|1 cup "
                            + "frozen hash browns|6 large tortillas|Salsa",
                    "Brown the sausage in a large pan, then add the hash browns and cook "
                            + "until crisp, about 6 minutes.|Push it aside, scramble the "
                            + "eggs in the same pan, and mix it all together.|Divide "
                            + "between the tortillas with the cheese and roll up, ends "
                            + "tucked in.|Eat now, or wrap each in foil and freeze. "
                            + "Reheat unwrapped in the microwave, 2 minutes."},
            {MEALS, "Overnight oats", "5 minutes, the night before  •  serves 1",
                    "Half cup rolled oats|Half cup milk|Quarter cup yogurt|1 tsp honey or "
                            + "maple syrup|Fruit, nuts or peanut butter",
                    "Stir the oats, milk, yogurt and honey together in a jar.|Lid on, "
                            + "into the fridge overnight.|Top with fruit and nuts in the "
                            + "morning. Eat cold."},
            {MEALS, "Greek chicken salad", "15 minutes  •  serves 2",
                    "2 cooked chicken breasts, sliced|1 cucumber, chopped|2 tomatoes, "
                            + "chopped|Quarter red onion, sliced thin|Half cup feta|"
                            + "Olives|2 tbsp olive oil|1 tbsp red wine vinegar or lemon|"
                            + "Half tsp oregano|Salt",
                    "Toss the vegetables with the oil, vinegar, oregano and salt.|Top with "
                            + "the chicken, feta and olives."},
    };
}
