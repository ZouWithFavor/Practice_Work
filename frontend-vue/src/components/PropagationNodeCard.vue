<script setup>
import { computed } from "vue";

const props = defineProps({
  post: {
    type: Object,
    required: true
  },
  index: {
    type: Number,
    required: true
  },
  expanded: {
    type: Boolean,
    default: false
  }
});

const emit = defineEmits(["remove", "toggle"]);

const summaryText = computed(() => {
  const text = String(props.post.text || "").trim();

  if (!text) {
    return "这条传播记录还没有填写内容";
  }

  return text.length > 120 ? `${text.slice(0, 120)}…` : text;
});
</script>

<template>
  <article class="propagation-card" :class="{ 'is-collapsed': !expanded }">
    <div class="propagation-head">
      <div>
        <p class="node-kicker">传播节点 {{ index + 1 }}</p>
        <h4>{{ post.user.name || post.user.screen_name || "未命名账号" }}</h4>
      </div>

      <div class="action-group">
        <button class="soft-button" type="button" @click="emit('toggle', index)">
          {{ expanded ? "收起编辑" : "展开编辑" }}
        </button>
        <button class="danger-button" type="button" @click="emit('remove', index)">删除节点</button>
      </div>
    </div>

    <div v-if="!expanded" class="propagation-summary">
      <div class="example-meta">
        <span>{{ post.id_str || "未填写编号" }}</span>
        <span>{{ post.in_reply_to_status_id_str ? `回复 ${post.in_reply_to_status_id_str}` : "未填写上游节点" }}</span>
        <span>{{ post.created_at || "未填写发布时间" }}</span>
      </div>
      <p>{{ summaryText }}</p>
    </div>

    <template v-else>
      <div class="field-grid three-column">
        <label class="field">
          <span>节点编号</span>
          <input v-model="post.id_str" type="text" maxlength="64" placeholder="例如：0002" />
        </label>
        <label class="field">
          <span>回复对象编号</span>
          <input v-model="post.in_reply_to_status_id_str" type="text" maxlength="64" placeholder="例如：0001" />
        </label>
        <label class="field">
          <span>发布时间</span>
          <input v-model="post.created_at" type="text" maxlength="40" placeholder="例如：2015-01-07 12:20:01" />
        </label>
      </div>

      <label class="field">
        <span>传播内容</span>
        <textarea v-model="post.text" rows="4" maxlength="3000" placeholder="请输入这条传播记录的内容"></textarea>
      </label>

      <div class="field-grid three-column">
        <label class="field">
          <span>账号名称</span>
          <input v-model="post.user.screen_name" type="text" maxlength="100" placeholder="例如：用户甲账号" />
        </label>
        <label class="field">
          <span>显示名称</span>
          <input v-model="post.user.name" type="text" maxlength="100" placeholder="例如：用户甲" />
        </label>
        <label class="field">
          <span>账号创建时间</span>
          <input v-model="post.user.created_at" type="text" maxlength="40" placeholder="例如：2014-07-07 02:26:03" />
        </label>
      </div>

      <label class="field">
        <span>账号简介</span>
        <input v-model="post.user.description" type="text" maxlength="500" placeholder="例如：新闻观察者" />
      </label>

      <div class="field-grid three-column">
        <label class="field">
          <span>粉丝数</span>
          <input v-model.number="post.user.followers_count" type="number" min="0" step="1" inputmode="numeric" />
        </label>
        <label class="field">
          <span>关注数</span>
          <input v-model.number="post.user.friends_count" type="number" min="0" step="1" inputmode="numeric" />
        </label>
        <label class="field">
          <span>发帖数</span>
          <input v-model.number="post.user.statuses_count" type="number" min="0" step="1" inputmode="numeric" />
        </label>
      </div>

      <div class="toggle-row">
        <label class="checkbox-field">
          <input v-model="post.user.verified" type="checkbox" />
          <span>已认证账号</span>
        </label>
        <label class="checkbox-field">
          <input v-model="post.user.geo_enabled" type="checkbox" />
          <span>开启地理位置</span>
        </label>
      </div>
    </template>
  </article>
</template>
