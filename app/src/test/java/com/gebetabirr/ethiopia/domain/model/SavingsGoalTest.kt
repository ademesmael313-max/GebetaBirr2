package com.gebetabirr.ethiopia.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SavingsGoalTest {

    @Test
    fun progressIsClampedToGoalRange() {
        assertEquals(0.5f, SavingsGoal(savedAmount = 50.0, targetAmount = 100.0).progress, 0.001f)
        assertEquals(1.0f, SavingsGoal(savedAmount = 150.0, targetAmount = 100.0).progress, 0.0f)
        assertEquals(0.0f, SavingsGoal(savedAmount = 20.0, targetAmount = 0.0).progress, 0.0f)
    }
}
