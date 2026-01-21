<template>
  <div class="ai-chat-page">
    <!-- 侧边栏开关（移动端） -->
    <div class="sidebar-toggle" @click="toggleSidebar">
      <i class="fas fa-bars" />
    </div>

    <!-- 历史对话侧边栏 -->
    <div class="chat-sidebar" :class="{ collapsed: !sidebarVisible }">
      <div class="sidebar-header">
        <h2>历史对话</h2>
        <a-button type="text" class="new-chat-btn" @click="handleNewChat">
          新建对话
        </a-button>
      </div>

      <div class="session-list">
        <div
          v-for="session in sessionList"
          :key="session.sessionId"
          class="session-item"
          :class="{ active: session.sessionId === currentSessionId }"
          @click="switchSession(session.sessionId)"
        >
          <div class="session-info">
            <div class="session-title">
              {{ session.title || '未命名对话' }}
            </div>
            <!-- 新增：最后消息预览（如果会话有最后消息字段） -->
            <div v-if="session.lastMessage" class="session-last-msg">
              {{
                session.lastMessage.length > 20
                  ? session.lastMessage.substring(0, 20) + '...'
                  : session.lastMessage
              }}
            </div>
            <!-- 新增：会话时间 -->
            <div v-if="session.updateTime" class="session-time">
              {{ formatTime(session.updateTime) }}
            </div>
          </div>
          <!-- 新增：编辑标题按钮 -->
          <div class="session-actions">
            <a-button
              type="text"
              icon="编辑"
              class="edit-session-btn"
              @click.stop="openEditTitleModal(session)"
            />
            <a-button
              type="text"
              icon="删除"
              class="delete-session-btn"
              @click.stop="handleDeleteSession(session.sessionId)"
            />
          </div>
        </div>

        <!-- 空状态 -->
        <div v-if="sessionList.length === 0" class="empty-session">
          <i class="fas fa-comment-slash" />
          <p>暂无历史对话</p>
        </div>
      </div>
    </div>

    <!-- 对话容器 -->
    <div class="chat-container">
      <!-- 聊天头部 -->
      <div class="chat-header">
        <div class="header-icon">
          <i class="fas fa-comments" />
        </div>
        <div class="header-content">
          <h1>{{ currentSessionTitle || '非遗智能助手' }}</h1>
          <p>探索非遗知识 · 传承文化瑰宝</p>
        </div>
        <!-- 头部操作按钮 -->
        <div class="header-actions">
          <a-button type="text" @click="handleNewChat"> 新建对话 </a-button>
          <a-button
            v-if="currentSessionId"
            type="text"
            @click="handleDeleteCurrentSession"
          >
            删除当前对话
          </a-button>
        </div>
      </div>

      <!-- 消息列表 -->
      <div ref="messagesContainer" class="messages-container">
        <!-- 新增：切换会话加载状态 -->
        <div v-if="loadingMessages" class="loading-container">
          <div class="typing-indicator"><span /><span /><span /></div>
          <p>加载对话详情中...</p>
        </div>
        <!-- 欢迎消息 -->
        <div
          v-if="messages.length === 0 && !loading"
          class="message ai-message welcome-message"
        >
          <div class="message-avatar">
            <i class="fas fa-robot" />
          </div>
          <div class="message-content">
            <div class="message-text">
              <p class="welcome-title">您好，我是非遗智能助手</p>
              <p>我可以帮您了解：</p>
              <ul class="welcome-list">
                <li>• 非遗作品知识（苏绣、蜀绣、皮影戏、风筝、瓷器等）</li>
                <li>• 传承人信息和代表作品</li>
                <li>• 平台活动和课程推荐</li>
                <li>• 非遗手办商城咨询</li>
              </ul>
              <p class="welcome-footer">请问有什么可以帮助您的吗？</p>
            </div>
          </div>
        </div>

        <!-- 历史消息 -->
        <div
          v-for="(message, index) in messages"
          :key="index"
          class="message"
          :class="message.role === 'user' ? 'user-message' : 'ai-message'"
        >
          <div v-if="message.role === 'assistant'" class="message-avatar">
            <i class="fas fa-robot" />
          </div>
          <div class="message-content">
            <div class="message-text" v-html="formatMessage(message.content)" />
            <div class="message-time">
              {{ formatTime(message.createTime) }}
            </div>
          </div>
          <div
            v-if="message.role === 'user'"
            class="message-avatar user-avatar"
          >
            <i class="fas fa-user" />
          </div>
        </div>

        <!-- 加载中 -->
        <div v-if="loading" class="message ai-message">
          <div class="message-avatar">
            <i class="fas fa-robot" />
          </div>
          <div class="message-content">
            <div class="typing-indicator">
              <span />
              <span />
              <span />
            </div>
          </div>
        </div>
      </div>

      <!-- 输入框 -->
      <div class="input-area">
        <a-textarea
          v-model:value="inputMessage"
          placeholder="请输入您的问题..."
          :auto-size="{ minRows: 2, maxRows: 4 }"
          :maxlength="500"
          @press-enter="handleSend"
        />
        <a-button
          type="primary"
          :loading="loading"
          :disabled="!inputMessage.trim()"
          @click="handleSend"
        >
          <i class="fas fa-paper-plane" />
          发送
        </a-button>
      </div>
    </div>
    <!-- 新增：编辑标题弹窗 -->
    <a-modal
      v-model:open="editTitleModalVisible"
      title="修改对话标题"
      ok-text="保存"
      cancel-text="取消"
      @ok="handleSaveTitle"
    >
      <a-input
        v-model:value="newSessionTitle"
        placeholder="请输入对话标题（最多20个字）"
        :maxlength="20"
        autofocus
      />
    </a-modal>
  </div>
</template>

<script setup>
import { ref, onMounted, nextTick, watch, onUnmounted, computed } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { fetchEventSource } from '@microsoft/fetch-event-source'
import { useUserStore } from '@/store/user'
import { marked } from 'marked'
import {
  createSession as createSessionApi,
  getSessionMessages,
  getChatStreamUrl,
  getSessionList,
  deleteSession as deleteSessionApi,
  updateSessionTitle,
} from '@/api/AiChatApi'

// 配置 marked
marked.setOptions({
  breaks: true,
  gfm: true,
  headerIds: false,
  mangle: false,
  pedantic: false,
})

const userStore = useUserStore()
const inputMessage = ref('')
const messages = ref([])
const loading = ref(false)
const messagesContainer = ref(null)
const currentSessionId = ref(null)
const currentSessionTitle = ref('')
const sessionList = ref([])
const sidebarVisible = ref(true) // 侧边栏是否可见
const isMobile = ref(false) // 是否为移动端
// 在原有响应式变量后新增
const loadingMessages = ref(false) // 新增：对话详情加载状态
// 新增：编辑标题相关变量
const editTitleModalVisible = ref(false)
const newSessionTitle = ref('')
const currentEditSession = ref(null)

// 新增：计算属性 - 获取当前会话
// const currentSession = computed(() => {
//   return (
//     sessionList.value.find(
//       (item) => item.sessionId === currentSessionId.value
//     ) || null
//   )
// })
// 检测设备类型
const checkDevice = () => {
  isMobile.value = window.innerWidth < 768
  sidebarVisible.value = !isMobile.value // 移动端默认隐藏侧边栏
}

// 切换侧边栏显示/隐藏
const toggleSidebar = () => {
  sidebarVisible.value = !sidebarVisible.value
}

// 获取会话列表
const fetchSessionList = async () => {
  try {
    const response = await getSessionList({
      showDefaultMsg: false,
      // 移除回调，改用 await 接收返回值
    })

    // 处理响应数据（根据实际返回格式调整）
    console.log('getSessionList 原始响应:', response)
    const list = response || {}
    const sessionData = list.data || list || [] // 兼容不同返回格式

    console.log('获取会话列表成功:', sessionData)
    sessionList.value = sessionData

    // 默认选中第一个会话
    if (sessionList.value.length > 0 && !currentSessionId.value) {
      switchSession(sessionList.value[0].sessionId)
    }
  } catch (apiError) {
    // 捕获 Promise 风格 API 的错误
    console.error('getSessionList Promise 错误:', apiError)
    message.warning('会话列表加载失败：' + (apiError.message || '未知错误'))
  }
}

// 创建会话
const createSession = async (title = '新对话') => {
  return new Promise((resolve, reject) => {
    createSessionApi(title, {
      showDefaultMsg: false,
      onSuccess: (sessionId) => {
        currentSessionId.value = sessionId
        currentSessionTitle.value = title
        console.log('会话创建成功，sessionId:', currentSessionId.value)
        fetchSessionList() // 创建后刷新列表
        resolve(sessionId)
      },
      onError: (error) => {
        message.error('创建会话失败')
        console.error('创建会话失败:', error)
        reject(error)
      },
    })
  })
}

// 新建对话
const handleNewChat = async () => {
  loading.value = false
  messages.value = []
  inputMessage.value = ''
  await createSession()
  //'非遗咨询-' + new Date().toLocaleTimeString().replace(/:/g, '')
  scrollToBottom()
}

// 切换会话
// 替换原有switchSession方法
const switchSession = async (sessionId) => {
  if (sessionId === currentSessionId.value) {
    // 移动端点击已选中会话，隐藏侧边栏
    if (isMobile.value) {
      sidebarVisible.value = false
    }
    return
  }

  // 新增：显示加载状态
  loadingMessages.value = true
  currentSessionId.value = sessionId
  try {
    // 更新当前会话标题
    const currentSession = sessionList.value.find(
      (item) => item.sessionId === sessionId
    )
    currentSessionTitle.value = currentSession?.title || '未命名对话1'

    // 加载对应会话的消息
    await loadMessages()

    // 移动端切换后隐藏侧边栏
    if (isMobile.value) {
      sidebarVisible.value = false
    }
  } catch (error) {
    console.error('切换会话失败:', error)
    message.error('加载对话详情失败')
  } finally {
    // 新增：隐藏加载状态
    loadingMessages.value = false
  }
}
// 新增：打开编辑标题弹窗
const openEditTitleModal = (session) => {
  if (!session) return
  currentEditSession.value = session
  newSessionTitle.value = session.title || ''
  editTitleModalVisible.value = true
}

// 新增：保存修改后的标题
const handleSaveTitle = async () => {
  if (!currentEditSession.value || !newSessionTitle.value.trim()) {
    message.warning('标题不能为空')
    return
  }
  try {
    const sessionId = currentEditSession.value.sessionId
    const title = newSessionTitle.value.trim()
    await updateSessionTitle(sessionId, title, {
      showDefaultMsg: false,
    })

    message.success('标题修改成功')
    await fetchSessionList()

    // 确保类型一致后再比较
    if (String(sessionId) === String(currentSessionId.value)) {
      currentSessionTitle.value = title
    }

    editTitleModalVisible.value = false
  } catch (error) {
    console.error('修改标题失败:', error)
    message.error(`标题修改失败: ${error.message || '请重试'}`)
  }
}
// 删除会话
const handleDeleteSession = async (sessionId) => {
  if (sessionId === currentSessionId.value) {
    Modal.confirm({
      title: '确认删除',
      content: '删除当前会话后，该会话的所有消息将被清除，是否继续？',
      okText: '确认',
      cancelText: '取消',
      onOk: async () => {
        await deleteSessionHandler(sessionId)
      },
    })
  } else {
    Modal.confirm({
      title: '确认删除',
      content: '删除该会话后，所有消息将被清除，是否继续？',
      okText: '确认',
      cancelText: '取消',
      onOk: async () => {
        await deleteSessionHandler(sessionId)
      },
    })
  }
}

// 删除当前会话
const handleDeleteCurrentSession = async () => {
  if (!currentSessionId.value) return
  await handleDeleteSession(currentSessionId.value)
}

// 执行删除会话逻辑
const deleteSessionHandler = async (sessionId) => {
  try {
    // 步骤1：删除前清空所有现有弹窗（避免残留）
    message.destroy()
    const response = await deleteSessionApi(sessionId, {
      showDefaultMsg: false,
      successMsg: '', // 额外兜底：强制清空成功提示（适配部分API封装）
      errorMsg: '', // 额外兜底：强制清空错误提示
    })

    // Promise 成功后手动执行原 onSuccess 逻辑
    message.success('会话删除成功')
    // 刷新会话列表（需等待列表刷新完成）
    await fetchSessionList()

    // 如果删除的是当前会话
    if (sessionId === currentSessionId.value) {
      currentSessionId.value = null
      currentSessionTitle.value = ''
      messages.value = []

      // 等待会话列表刷新后，再判断是否有剩余会话
      if (sessionList.value.length > 0) {
        await switchSession(sessionList.value[0].sessionId)
      } else {
        // 没有会话则创建新的
        await createSession()
      }
    }
  } catch (apiError) {
    // 步骤1：删除前清空所有现有弹窗（避免残留）
    message.destroy()
    // Promise 失败后执行原 onError 逻辑
    message.error('删除会话失败')
    console.error('删除会话失败:', apiError)
  }
}

// 加载历史消息
const loadMessages = async () => {
  console.log('加载历史消息' + currentSessionId.value)
  if (!currentSessionId.value) return

  loadingMessages.value = true // 新增
  try {
    getSessionMessages(currentSessionId.value, {
      showDefaultMsg: false,
      onSuccess: (messageList) => {
        messages.value = messageList || []
        scrollToBottom()
      },
      onError: (error) => {
        console.error('加载消息失败:', error)
        message.error('加载对话详情失败')
      },
    })
  } catch (error) {
    console.error('加载消息异常:', error)
  } finally {
    loadingMessages.value = false // 新增
  }
}

// 发送消息
const handleSend = async () => {
  if (!inputMessage.value.trim() || loading.value) return

  const userMessage = inputMessage.value.trim()
  inputMessage.value = ''

  // 添加用户消息
  messages.value.push({
    role: 'user',
    content: userMessage,
    createTime: new Date().toISOString(),
  })

  scrollToBottom()
  loading.value = true

  try {
    let aiResponse = ''

    // 从 userStore 获取 token
    const token = userStore.token
    if (!token) {
      message.error('请先登录')
      loading.value = false
      return
    }

    // 检查会话ID
    if (!currentSessionId.value) {
      await createSession() // 无会话则创建
    }

    console.log('发送消息到会话:', currentSessionId.value)
    console.log('用户消息:', userMessage)

    // 获取SSE流式对话URL
    const apiUrl = getChatStreamUrl()

    // 使用 AbortController 控制请求
    const abortController = new AbortController()

    await fetchEventSource(apiUrl, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({
        sessionId: currentSessionId.value,
        userMessage: userMessage,
      }),
      signal: abortController.signal,
      openWhenHidden: true,
      onmessage(event) {
        console.log(
          '收到SSE消息，event.data:',
          event.data,
          '长度:',
          event.data.length
        )
        // 核心修复：去除多余的data: 前缀
        let rawData = event.data.trim()
        if (rawData.startsWith('data: ')) {
          rawData = rawData.substring(6)
        }

        // 解析JSON
        let data
        try {
          data = JSON.parse(rawData)
        } catch (e) {
          console.warn('解析SSE数据失败：', e, '原始数据：', rawData)
          return
        }

        if (data.done === true) {
          loading.value = false
          console.log('SSE流结束，完整响应:', aiResponse)
          // 保存完整回复到后端
          saveAssistantReply(currentSessionId.value, aiResponse)
          // 更新会话标题（如果是新会话）
          const currentSession = sessionList.value.find(
            (item) => item.sessionId === currentSessionId.value
          )
          if (
            currentSession &&
            (currentSession.title === '未命名对话' ||
              currentSession.title.startsWith('非遗咨询-') ||
              currentSession.title.startsWith('新对话'))
          ) {
            // 截取前20个字符作为标题
            const newTitle =
              userMessage.substring(0, 20) +
              (userMessage.length > 20 ? '...' : '')
            updateSessionTitle(currentSessionId.value, newTitle, {
              onSuccess: () => {
                currentSessionTitle.value = newTitle
                fetchSessionList()
              },
            })
          }
          return
        }

        if (!data.success) {
          message.error(data.message || 'AI响应失败')
          loading.value = false
          return
        }

        if (data.answer) {
          aiResponse += data.answer
          // 更新UI
          const lastMessage = messages.value[messages.value.length - 1]
          if (lastMessage && lastMessage.role === 'assistant') {
            lastMessage.content = aiResponse
          } else {
            messages.value.push({
              role: 'assistant',
              content: aiResponse,
              createTime: new Date().toISOString(),
            })
          }
          scrollToBottom()
        }
      },
      onerror(error) {
        console.error('SSE错误:', error)
        loading.value = false
        return 999999999
      },
      onclose() {
        console.log('SSE连接已关闭')
        loading.value = false
      },
    })
  } catch (error) {
    console.error('发送消息失败:', error)
    loading.value = false
  }
}

// 保存助手回复
async function saveAssistantReply(sessionId, reply) {
  try {
    const formData = new FormData()
    formData.append('sessionId', sessionId)
    formData.append('answer', reply)
    formData.append('tokens', 0)

    await fetch('/api/ai-chat/save-stream-answer', {
      method: 'POST',
      body: formData,
    })
  } catch (e) {
    console.error('保存回复失败：', e)
  }
}

// 格式化消息
const formatMessage = (content) => {
  if (!content) return ''
  try {
    const normalizedContent = content.endsWith('\n') ? content : content + '\n'
    const html = marked.parse(normalizedContent)
    return html.trim()
  } catch (error) {
    console.error('Markdown 解析失败:', error)
    return content
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/\n/g, '<br/>')
  }
}

// 格式化时间
const formatTime = (time) => {
  if (!time) return ''
  const date = new Date(time)
  const hours = date.getHours().toString().padStart(2, '0')
  const minutes = date.getMinutes().toString().padStart(2, '0')
  return `${hours}:${minutes}`
}

// 滚动到底部
const scrollToBottom = () => {
  nextTick(() => {
    if (messagesContainer.value) {
      messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
    }
  })
}

// 监听窗口大小变化
watch(
  () => window.innerWidth,
  () => {
    checkDevice()
  }
)

// 初始化
onMounted(async () => {
  checkDevice()
  await fetchSessionList()
  console.log('会话列表:', sessionList.value.length)
  // 如果没有会话列表，创建新会话
  if (sessionList.value.length === 0) {
    await createSession()
  }
  window.addEventListener('resize', checkDevice)
})

// 清理监听
onUnmounted(() => {
  window.removeEventListener('resize', checkDevice)
})
</script>

<style scoped>
/* 1. 调整根容器高度，减去顶部导航栏高度（假设导航栏高60px，根据实际调整） */
.ai-chat-page {
  min-height: calc(100vh - 60px); /* 关键：减去导航栏高度 */
  background: #faf8f3;
  padding: 0;
  display: flex;
  overflow: hidden;
}

/* 侧边栏样式（保留原有，无需修改） */
.chat-sidebar {
  width: 280px;
  background: #fff;
  border-right: 1px solid #e8e8e8;
  height: 100vh;
  display: flex;
  flex-direction: column;
  transition: all 0.3s ease;
  z-index: 10;
  overflow-y: auto;
}

.chat-sidebar.collapsed {
  width: 0;
}

.sidebar-toggle {
  display: none;
  position: fixed;
  top: 16px;
  left: 16px;
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: #d4282d;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  z-index: 20;
  box-shadow: 0 2px 8px rgba(139, 69, 19, 0.3);
}

.sidebar-header {
  padding: 20px;
  border-bottom: 1px solid #e8e8e8;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.sidebar-header h2 {
  margin: 0;
  font-size: 18px;
  color: #d4282d;
  font-weight: 700;
}

.new-chat-btn {
  color: #d4282d !important;
  border-color: #d4282d !important;
}

.session-list {
  flex: 1;
  padding: 10px;
}

.session-item {
  padding: 12px 16px;
  border-radius: 8px;
  margin-bottom: 8px;
  cursor: pointer;
  display: flex;
  justify-content: space-between;
  align-items: center;
  transition: all 0.2s ease;
}

.session-item:hover {
  background: #faf8f3;
}

.session-item.active {
  background: rgba(139, 69, 19, 0.15);
  border-left: 4px solid #d4282d;
  transform: translateX(2px);
}

.session-title {
  flex: 1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  color: #333;
  font-size: 14px;
}

.delete-session-btn {
  opacity: 0;
  color: #ff4d4f !important;
  transition: opacity 0.2s ease;
}

.session-item:hover .delete-session-btn {
  opacity: 1;
}

.empty-session {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 200px;
  color: #999;
}

.empty-session i {
  font-size: 48px;
  margin-bottom: 16px;
  opacity: 0.5;
}

/* 2. 对话容器高度同步调整 */
.chat-container {
  flex: 1;
  max-width: calc(100% - 280px);
  background: #fff;
  display: flex;
  flex-direction: column;
  height: calc(100vh - 60px); /* 同样减去导航栏高度 */
  overflow: hidden;
}

.chat-sidebar.collapsed + .chat-container {
  max-width: 100%;
}

/* 聊天头部（保留原有） */
.chat-header {
  background: linear-gradient(135deg, #d4282d 0%, #b8252a 100%);
  color: #fff;
  padding: 28px 32px;
  display: flex;
  align-items: center;
  gap: 20px;
  border-bottom: 2px solid rgba(197, 165, 114, 0.3);
  justify-content: space-between;
}

.header-actions {
  display: flex;
  gap: 12px;
}

.header-actions .ant-btn {
  color: #fff !important;
  border-color: rgba(255, 255, 255, 0.3) !important;
}

.header-icon {
  width: 56px;
  height: 56px;
  background: rgba(255, 255, 255, 0.2);
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28px;
  flex-shrink: 0;
}

.header-content h1 {
  margin: 0 0 6px 0;
  font-size: 28px;
  font-weight: 700;
  font-family: 'SimSun', '宋体', serif;
  letter-spacing: 3px;
}

.header-content p {
  margin: 0;
  opacity: 0.95;
  font-size: 15px;
  letter-spacing: 1px;
}

/* 3. 消息容器保持弹性填充 */
.messages-container {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
  background: #faf8f3;
  padding-bottom: 16px;
}

/* 消息样式（保留原有） */
.message {
  display: flex;
  margin-bottom: 24px;
  align-items: flex-start;
}

.ai-message {
  justify-content: flex-start;
}

.user-message {
  justify-content: flex-end;
}

.message-avatar {
  width: 42px;
  height: 42px;
  border-radius: 50%;
  background: linear-gradient(135deg, #d4282d 0%, #b8252a 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 20px;
  flex-shrink: 0;
  box-shadow: 0 2px 8px rgba(139, 69, 19, 0.3);
}

.user-avatar {
  background: linear-gradient(135deg, #c5a572 0%, #daa520 100%);
}

.message-content {
  max-width: 70%;
  margin: 0 14px;
}

.user-message .message-content {
  margin: 0 14px 0 0;
}

.message-text {
  background: #fff;
  padding: 16px 20px;
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(139, 69, 19, 0.08);
  border: 1px solid #e8e8e8;
  line-height: 1.8;
  word-wrap: break-word;
  white-space: normal;
  overflow-wrap: break-word;
  color: #2c2c2c;
}

.user-message .message-text {
  background: linear-gradient(135deg, #d4282d 0%, #b8252a 100%);
  color: #fff;
  border: none;
}

/* 欢迎消息样式（保留原有） */
.welcome-message .message-text {
  background: linear-gradient(
    135deg,
    rgba(139, 69, 19, 0.04) 0%,
    rgba(197, 165, 114, 0.06) 100%
  );
  border: 2px solid #c5a572;
}

.welcome-title {
  font-size: 20px;
  font-weight: 700;
  color: #d4282d;
  margin-bottom: 16px;
  font-family: 'SimSun', '宋体', serif;
  letter-spacing: 2px;
}

.welcome-list {
  list-style: none;
  padding: 0;
  margin: 16px 0;
}

.welcome-list li {
  padding: 10px 0;
  color: #555;
  font-size: 15px;
  line-height: 1.8;
}

.welcome-footer {
  margin-top: 16px;
  color: #666;
  font-size: 15px;
  font-weight: 500;
}

/* Markdown 样式（保留原有） */
.message-text :deep(h1),
.message-text :deep(h2),
.message-text :deep(h3),
.message-text :deep(h4),
.message-text :deep(h5),
.message-text :deep(h6) {
  margin-top: 16px;
  margin-bottom: 8px;
  font-weight: 600;
  line-height: 1.4;
  font-family: 'SimSun', '宋体', serif;
  letter-spacing: 1px;
  color: #2c2c2c;
}

.message-text :deep(h1) {
  font-size: 1.5em;
}
.message-text :deep(h2) {
  font-size: 1.3em;
}
.message-text :deep(h3) {
  font-size: 1.1em;
  color: #d4282d;
}

.message-text :deep(p) {
  margin: 8px 0;
  line-height: 1.8;
  white-space: pre-wrap;
}

.message-text :deep(p:first-child) {
  margin-top: 0;
}

.message-text :deep(p:last-child) {
  margin-bottom: 0;
}

.message-text :deep(ul),
.message-text :deep(ol) {
  margin: 8px 0;
  padding-left: 24px;
}

.message-text :deep(li) {
  margin: 4px 0;
  line-height: 1.8;
  white-space: normal;
}

.message-text :deep(code) {
  background: rgba(139, 69, 19, 0.06);
  padding: 3px 8px;
  border-radius: 4px;
  font-family: 'Courier New', monospace;
  font-size: 0.9em;
  color: #d4282d;
}

.message-text :deep(pre) {
  background: #2c2c2c;
  color: #f8f8f2;
  padding: 16px;
  border-radius: 8px;
  overflow-x: auto;
  margin: 16px 0;
  border: 1px solid #e8e8e8;
}

.message-text :deep(pre code) {
  background: transparent;
  padding: 0;
  color: inherit;
}

.message-text :deep(blockquote) {
  border-left: 4px solid #d4282d;
  padding-left: 16px;
  margin: 16px 0;
  color: #666;
  font-style: italic;
  background: rgba(139, 69, 19, 0.03);
  padding: 12px 16px;
  border-radius: 4px;
}

.message-text :deep(a) {
  color: #d4282d;
  text-decoration: none;
  border-bottom: 1px solid transparent;
  transition: border-color 0.3s;
}

.message-text :deep(a:hover) {
  border-bottom-color: #d4282d;
}

.message-text :deep(strong) {
  font-weight: 700;
  color: #2c2c2c;
}

.message-text :deep(em) {
  font-style: italic;
}

.message-text :deep(hr) {
  border: none;
  border-top: 2px solid #e8e8e8;
  margin: 20px 0;
}

.message-text :deep(table) {
  border-collapse: collapse;
  width: 100%;
  margin: 16px 0;
}

.message-text :deep(th),
.message-text :deep(td) {
  border: 1px solid #e8e8e8;
  padding: 10px;
  text-align: left;
}

.message-text :deep(th) {
  background: rgba(139, 69, 19, 0.04);
  font-weight: 600;
  color: #2c2c2c;
}

/* 用户消息中的 Markdown 样式调整（保留原有） */
.user-message .message-text :deep(code) {
  background: rgba(255, 255, 255, 0.2);
  color: #fff;
}

.user-message .message-text :deep(pre) {
  background: rgba(0, 0, 0, 0.2);
}

.user-message .message-text :deep(a) {
  color: #fff;
  text-decoration: underline;
}

.user-message .message-text :deep(strong) {
  color: #fff;
}

.message-time {
  font-size: 12px;
  color: #999;
  margin-top: 6px;
  padding: 0 4px;
}

.typing-indicator {
  display: flex;
  gap: 8px;
  padding: 16px;
  background: rgba(139, 69, 19, 0.03);
  border-radius: 12px;
}

.typing-indicator span {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #d4282d;
  animation: typing 1.4s infinite ease-in-out;
}

.typing-indicator span:nth-child(2) {
  animation-delay: 0.2s;
}

.typing-indicator span:nth-child(3) {
  animation-delay: 0.4s;
}

@keyframes typing {
  0%,
  60%,
  100% {
    transform: translateY(0);
    opacity: 0.4;
  }
  30% {
    transform: translateY(-12px);
    opacity: 1;
  }
}

/* 4. 输入框固定在容器底部 */
.input-area {
  padding: 24px;
  background: #fff;
  border-top: 2px solid #e8e8e8;
  display: flex;
  gap: 16px;
  align-items: flex-end;
  max-height: 200px;
  flex-shrink: 0;
}

.input-area :deep(.ant-input) {
  flex: 1;
  border-radius: 8px;
  font-size: 15px;
  border: 1px solid #e8e8e8;

  &:focus {
    border-color: #d4282d;
    box-shadow: 0 0 0 2px rgba(139, 69, 19, 0.1);
  }
}

.input-area :deep(.ant-btn-primary) {
  border-radius: 8px;
  height: auto;
  padding: 10px 28px;
  background: linear-gradient(135deg, #d4282d 0%, #b8252a 100%);
  border: none;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 2px;

  &:hover:not(:disabled) {
    transform: translateY(-2px);
    box-shadow: 0 4px 12px rgba(139, 69, 19, 0.4);
  }

  i {
    margin-right: 6px;
  }
}

/* 自定义滚动条（保留原有） */
.messages-container::-webkit-scrollbar,
.chat-sidebar::-webkit-scrollbar {
  width: 8px;
}

.messages-container::-webkit-scrollbar-track,
.chat-sidebar::-webkit-scrollbar-track {
  background: rgba(139, 69, 19, 0.05);
  border-radius: 4px;
}

.messages-container::-webkit-scrollbar-thumb,
.chat-sidebar::-webkit-scrollbar-thumb {
  background: rgba(139, 69, 19, 0.2);
  border-radius: 4px;
}

.messages-container::-webkit-scrollbar-thumb:hover,
.chat-sidebar::-webkit-scrollbar-thumb:hover {
  background: rgba(139, 69, 19, 0.3);
}

/* 5. 移动端适配（同样减去导航栏高度） */
@media (max-width: 768px) {
  .ai-chat-page {
    min-height: calc(100vh - 60px);
  }
  .chat-container {
    max-width: 100%;
    width: 100%;
    height: calc(100vh - 60px);
  }
}

/* 对话详情加载状态（保留原有） */
.loading-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 200px;
  color: #999;
}

/* 会话项信息排版（保留原有） */
.session-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.session-last-msg {
  font-size: 12px;
  color: #999;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.session-time {
  font-size: 11px;
  color: #ccc;
}

/* 会话项hover效果增强（保留原有） */
.session-item {
  transition: all 0.2s ease;
}
.session-item:hover {
  background: #faf8f3;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
}
/* 会话操作按钮容器 */
.session-actions {
  display: flex;
  gap: 4px;
  align-items: center;
}

/* 编辑标题按钮样式 */
.edit-session-btn {
  opacity: 0;
  color: #1890ff !important;
  transition: opacity 0.2s ease;
  font-size: 12px;
}

.session-item:hover .edit-session-btn {
  opacity: 1;
}

/* 标题可点击样式 */
.header-content h1 {
  cursor: pointer;
  transition: color 0.2s ease;
}

.header-content h1:hover {
  color: #f5f5f5;
}

/* 调整删除按钮样式，和编辑按钮对齐 */
.delete-session-btn {
  opacity: 0;
  color: #ff4d4f !important;
  transition: opacity 0.2s ease;
  font-size: 12px;
}
</style>
