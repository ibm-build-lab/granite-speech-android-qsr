package com.example.granitechat.data

import android.content.Context
import android.util.Log
import com.example.granitechat.data.model.MenuItem
import org.json.JSONObject

/**
 * Repository providing menu data for the CAB Kiosk order-taking system.
 * Menu is loaded dynamically from assets/menu.json
 * Keyword aliases are loaded from assets/menu-aliases.json
 */
object MenuRepository {

    private const val TAG = "MenuRepository"
    private const val MENU_FILENAME = "menu.json"
    private const val ALIASES_FILENAME = "menu-aliases.json"

    // Available modifiers for burgers and wraps
    var availableVeggies: List<String> = emptyList()
        private set
    var availableSauces: List<String> = emptyList()
        private set
    var modifierActions: List<String> = emptyList()
        private set

    private var menuItems: List<MenuItem> = emptyList()
    private var itemAliases: Map<String, List<String>> = emptyMap()
    private var isInitialized = false

    /**
     * Initializes the menu repository by loading menu data from assets.
     * Should be called once when the app starts.
     */
    fun initialize(context: Context) {
        if (isInitialized) {
            Log.d(TAG, "Menu already initialized, skipping")
            return
        }

        // Load menu items (required - fail if missing)
        val menuJson = context.assets.open(MENU_FILENAME).bufferedReader().use { it.readText() }
        parseMenuJson(menuJson)
        Log.i(TAG, "Menu loaded successfully: ${menuItems.size} items")

        // Load aliases (optional - continue without if missing)
        try {
            val aliasesJson = context.assets.open(ALIASES_FILENAME).bufferedReader().use { it.readText() }
            parseAliasesJson(aliasesJson)
            Log.i(TAG, "Aliases loaded successfully: ${itemAliases.size} items with aliases")
        } catch (e: Exception) {
            Log.w(TAG, "Aliases file not found, using name-based matching only", e)
            itemAliases = emptyMap()
        }

        isInitialized = true
    }

    /**
     * Parses the menu JSON and populates the menu items list.
     */
    private fun parseMenuJson(jsonString: String) {
        val json = JSONObject(jsonString)
        val items = mutableListOf<MenuItem>()

        // Parse all_modifiers
        json.optJSONObject("all_modifiers")?.let { modifiers ->
            availableVeggies = modifiers.optJSONArray("veggies")?.let { arr ->
                (0 until arr.length()).map { arr.getString(it) }
            } ?: emptyList()

            availableSauces = modifiers.optJSONArray("sauces")?.let { arr ->
                (0 until arr.length()).map { arr.getString(it) }
            } ?: emptyList()

            modifierActions = modifiers.optJSONArray("modifier_actions")?.let { arr ->
                (0 until arr.length()).map { arr.getString(it) }
            } ?: emptyList()
        }

        // Parse categories
        val categoriesArray = json.getJSONArray("categories")
        for (i in 0 until categoriesArray.length()) {
            val category = categoriesArray.getJSONObject(i)
            val categoryName = category.getString("name")
            val itemsArray = category.getJSONArray("items")

            for (j in 0 until itemsArray.length()) {
                val itemJson = itemsArray.getJSONObject(j)
                val itemName = itemJson.getString("name")

                // Check if this is a drink with sizes
                if (itemJson.has("sizes")) {
                    val sizesArray = itemJson.getJSONArray("sizes")
                    for (k in 0 until sizesArray.length()) {
                        val sizeJson = sizesArray.getJSONObject(k)
                        items.add(
                            MenuItem(
                                id = "${itemName.lowercase().replace(" ", "_")}_${sizeJson.getString("size").lowercase()}",
                                productId = sizeJson.getString("product_id"),
                                name = itemName,
                                basePrice = sizeJson.getDouble("price"),
                                category = categoryName,
                                size = sizeJson.getString("size")
                            )
                        )
                    }
                } else {
                    // Regular menu item
                    val defaultModifiers = itemJson.optJSONArray("default_modifiers")?.let { arr ->
                        (0 until arr.length()).map { arr.getString(it) }
                    } ?: itemJson.optJSONArray("default_toppings")?.let { arr ->
                        (0 until arr.length()).map { arr.getString(it) }
                    } ?: emptyList()

                    val itemVeggies = itemJson.optJSONArray("available_veggies")?.let { arr ->
                        (0 until arr.length()).map { arr.getString(it) }
                    } ?: emptyList()

                    val itemSauces = itemJson.optJSONArray("available_sauces")?.let { arr ->
                        (0 until arr.length()).map { arr.getString(it) }
                    } ?: emptyList()

                    items.add(
                        MenuItem(
                            id = itemName.lowercase().replace(" ", "_").replace(Regex("[^a-z0-9_]"), ""),
                            productId = itemJson.getString("product_id"),
                            name = itemName,
                            basePrice = itemJson.getDouble("price"),
                            defaultModifiers = defaultModifiers,
                            availableVeggies = itemVeggies,
                            availableSauces = itemSauces,
                            category = categoryName
                        )
                    )
                }
            }
        }

        menuItems = items
    }

    /**
     * Parses the aliases JSON file.
     */
    private fun parseAliasesJson(jsonString: String) {
        val json = JSONObject(jsonString)
        val aliasesObj = json.getJSONObject("aliases")
        val aliases = mutableMapOf<String, List<String>>()

        val keys = aliasesObj.keys()
        while (keys.hasNext()) {
            val itemName = keys.next()
            val aliasArray = aliasesObj.getJSONArray(itemName)
            val aliasList = (0 until aliasArray.length()).map {
                aliasArray.getString(it).lowercase().replace(Regex("[^a-z0-9]"), "")
            }
            aliases[itemName] = aliasList
        }

        itemAliases = aliases
    }

    /**
     * Returns all available menu items.
     */
    fun getAllItems(): List<MenuItem> = menuItems

    /**
     * Finds a menu item by exact name match.
     */
    fun findByName(name: String): MenuItem? =
        menuItems.find { it.name.equals(name, ignoreCase = true) && it.size == null }

    /**
     * Finds a menu item by product ID.
     */
    fun findByProductId(productId: String): MenuItem? =
        menuItems.find { it.productId == productId }

    /**
     * Finds a drink by name and size.
     */
    fun findDrinkByNameAndSize(name: String, size: String): MenuItem? {
        val normalizedSize = size.uppercase()
        return menuItems.find {
            it.name.equals(name, ignoreCase = true) && it.size == normalizedSize
        }
    }

    /**
     * Finds a menu item by partial name match (fuzzy matching).
     */
    fun findByPartialName(query: String, size: String? = null): MenuItem? {
        val compactQuery = query.lowercase().replace(Regex("[^a-z0-9]"), "")
        Log.d(TAG, "findByPartialName query='$query' compact='$compactQuery' size=$size")

        // Try exact match first
        if (size != null) {
            findDrinkByNameAndSize(query, size)?.let {
                Log.d(TAG, "Found drink with size: ${it.name} ${it.size}")
                return it
            }
        }

        findByName(query)?.let {
            Log.d(TAG, "Found exact match: ${it.name}")
            return it
        }

        // Try compact match
        val candidateItems = if (size != null) {
            menuItems.filter { it.size == size.uppercase() }
        } else {
            menuItems.filter { it.size == null }
        }

        candidateItems.find { item ->
            val compactName = item.name.lowercase().replace(Regex("[^a-z0-9]"), "")
            compactQuery.contains(compactName) || compactName.contains(compactQuery)
        }?.let {
            Log.d(TAG, "Found compact match: ${it.name}")
            return it
        }

        // Alias-based matching
        Log.d(TAG, "Trying alias match...")
        return findByAlias(compactQuery, size)
    }

    /**
     * Finds items by alias matching using externalized aliases.
     */
    private fun findByAlias(compactQuery: String, size: String?): MenuItem? {
        val drinkSize = size?.uppercase() ?: "MD"

        for ((itemName, aliases) in itemAliases) {
            if (aliases.any { compactQuery.contains(it) || it.contains(compactQuery) }) {
                Log.d(TAG, "Alias match: $itemName")

                // Check if it's a drink (has size variants)
                val drinkItem = menuItems.find { it.name == itemName && it.size == drinkSize }
                if (drinkItem != null) return drinkItem

                // Otherwise return non-drink item
                return menuItems.find { it.name == itemName && it.size == null }
            }
        }

        // Fallback: try matching against item names directly
        val uniqueNames = menuItems.map { it.name }.distinct()
        for (name in uniqueNames) {
            val compactName = name.lowercase().replace(Regex("[^a-z0-9]"), "")
            val words = name.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 2 }

            if (words.any { compactQuery.contains(it) }) {
                Log.d(TAG, "Word match: $name")
                val drinkItem = menuItems.find { it.name == name && it.size == (size?.uppercase() ?: "MD") }
                if (drinkItem != null) return drinkItem
                return menuItems.find { it.name == name && it.size == null }
            }
        }

        Log.d(TAG, "No alias match found for: $compactQuery")
        return null
    }

    /**
     * Returns the menu as a formatted string for the LLM prompt.
     */
    fun getMenuDescription(): String {
        return buildString {
            appendLine("MENU:")
            var currentCategory = ""
            menuItems.filter { it.size == null || it.size == "MD" }.forEach { item ->
                if (item.category != currentCategory) {
                    currentCategory = item.category
                    appendLine("\n${currentCategory.uppercase()}:")
                }
                if (item.size != null) {
                    appendLine("- ${item.name} (${item.productId}): \$${String.format("%.2f", item.basePrice)} [${item.size}]")
                } else {
                    appendLine("- ${item.name} (${item.productId}): \$${String.format("%.2f", item.basePrice)}")
                }
                if (item.defaultModifiers.isNotEmpty()) {
                    appendLine("  Default: ${item.defaultModifiers.joinToString(", ")}")
                }
            }
        }
    }
}
