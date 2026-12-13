<script setup>
import { ref } from 'vue'
import { onReachBottom, onReady } from '@dcloudio/uni-app'
import OrderList from '../../components/OrderList.vue'
import { usePatientPage } from '../../services/page.js'

const list = ref(null)
usePatientPage(() => list.value?.refresh())
onReady(() => list.value?.refresh())
onReachBottom(() => list.value?.next())
</script>

<template>
  <OrderList ref="list" conversations />
</template>
