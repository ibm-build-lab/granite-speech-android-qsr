package com.example.granitechat.data.model

import java.util.UUID

/**
 * Represents a menu item available for ordering.
 */
data class MenuItem(
    val id: String,              // Internal ID
    val productId: String,       // Product ID from POS system
    val name: String,
    val basePrice: Double,
    val defaultModifiers: List<String> = emptyList(),
    val availableVeggies: List<String> = emptyList(),
    val availableSauces: List<String> = emptyList(),
    val category: String = "",
    val size: String? = null     // For drinks: SM, MD, LG
)

/**
 * Represents a single item in an order.
 */
data class OrderItem(
    val id: String = UUID.randomUUID().toString(),
    val menuItem: MenuItem,
    val quantity: Int = 1,
    val size: String? = null,    // For drinks: SM, MD, LG
    val addedModifiers: List<String> = emptyList(),
    val removedModifiers: List<String> = emptyList(),
    val extraModifiers: List<String> = emptyList(),   // Extra amount
    val lightModifiers: List<String> = emptyList(),   // Light amount
    val sideModifiers: List<String> = emptyList(),    // On the side
    val extraCharges: Double = 0.0
) {
    val totalPrice: Double get() = (menuItem.basePrice + extraCharges) * quantity

    val activeModifiers: List<String> get() =
        (menuItem.defaultModifiers - removedModifiers.toSet()) + addedModifiers

    // Legacy compatibility
    val addedToppings: List<String> get() = addedModifiers
    val removedToppings: List<String> get() = removedModifiers
    val activeToppings: List<String> get() = activeModifiers
}

/**
 * Represents the current order.
 */
data class Order(
    val items: List<OrderItem> = emptyList(),
    val isComplete: Boolean = false
) {
    val total: Double get() = items.sumOf { it.totalPrice }
    val itemCount: Int get() = items.sumOf { it.quantity }
    val isEmpty: Boolean get() = items.isEmpty()
}
