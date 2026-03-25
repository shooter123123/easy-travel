// DOM元素选择
const themeToggle = document.getElementById('themeToggle');
const searchBtn = document.getElementById('searchBtn');
const searchInput = document.getElementById('searchInput');
const chatMessages = document.getElementById('chatMessages');
const chatInput = document.getElementById('chatInput');
const sendBtn = document.getElementById('sendBtn');
const clearChat = document.getElementById('clearChat');
const closeChat = document.getElementById('closeChat');

// 主题切换功能
function initThemeToggle() {
    // 检查本地存储中的主题设置
    const savedTheme = localStorage.getItem('theme');
    if (savedTheme === 'dark' || (!savedTheme && window.matchMedia('(prefers-color-scheme: dark)').matches)) {
        document.body.classList.add('dark-theme');
        themeToggle.innerHTML = '<i class="fas fa-sun"></i>';
    }

    // 切换主题
    themeToggle.addEventListener('click', () => {
        document.body.classList.toggle('dark-theme');
        const isDark = document.body.classList.contains('dark-theme');
        localStorage.setItem('theme', isDark ? 'dark' : 'light');
        themeToggle.innerHTML = isDark ? '<i class="fas fa-sun"></i>' : '<i class="fas fa-moon"></i>';
    });
}

// 天气图标映射
const weatherIconMap = {
    '晴': 'fas fa-sun',
    '多云': 'fas fa-cloud-sun',
    '阴': 'fas fa-cloud',
    '小雨': 'fas fa-cloud-rain',
    '中雨': 'fas fa-cloud-showers-heavy',
    '大雨': 'fas fa-cloud-showers-heavy',
    '雷阵雨': 'fas fa-bolt',
    '雪': 'fas fa-snowflake',
    '雾': 'fas fa-smog',
    '霾': 'fas fa-smog'
};

// 添加聊天消息
function addMessage(content, isUser = false) {
    const messageDiv = document.createElement('div');
    messageDiv.className = `message ${isUser ? 'user-message' : 'bot-message'}`;
    
    const messageContent = document.createElement('div');
    messageContent.className = 'message-content';
    
    // 处理天气信息，添加图标
    let processedContent = content;
    if (!isUser && content.includes('天气')) {
        // 尝试为天气状况添加图标
        for (const [weather, icon] of Object.entries(weatherIconMap)) {
            if (content.includes(weather)) {
                processedContent = processedContent.replace(
                    weather,
                    `<i class="${icon}"></i> ${weather}`
                );
            }
        }
    }
    
    messageContent.innerHTML = `<p>${processedContent}</p>`;
    
    messageDiv.appendChild(messageContent);
    chatMessages.appendChild(messageDiv);
    
    // 滚动到底部
    chatMessages.scrollTop = chatMessages.scrollHeight;
}

// 发送消息到服务器
async function sendMessageToServer(message) {
    try {
        // 生成唯一的chatId
        const chatId = `chat_${Date.now()}`;
        
        // 调用后端API
        const response = await fetch('/api/travel/agent/dynamic', {
            method: 'POST',
            headers: {
                'Content-Type': 'text/plain',
                'chatId': chatId
            },
            body: message
        });
        
        if (!response.ok) {
            throw new Error('服务器响应错误');
        }
        
        const result = await response.text();
        return result;
    } catch (error) {
        console.error('发送消息失败:', error);
        return '抱歉，暂时无法为您提供帮助，请稍后再试。';
    }
}

// 处理发送消息
async function handleSendMessage() {
    const message = chatInput.value.trim();
    if (!message) return;
    
    // 清空输入框
    chatInput.value = '';
    
    // 添加用户消息
    addMessage(message, true);
    
    // 显示正在输入
    const typingDiv = document.createElement('div');
    typingDiv.className = 'message bot-message';
    typingDiv.innerHTML = '<div class="message-content"><p><i class="fas fa-typing"></i> 正在输入...</p></div>';
    chatMessages.appendChild(typingDiv);
    chatMessages.scrollTop = chatMessages.scrollHeight;
    
    try {
        // 发送消息到服务器
        const response = await sendMessageToServer(message);
        
        // 移除正在输入提示
        chatMessages.removeChild(typingDiv);
        
        // 添加机器人回复
        addMessage(response, false);
    } catch (error) {
        console.error('处理消息失败:', error);
        chatMessages.removeChild(typingDiv);
        addMessage('抱歉，处理您的请求时出现错误，请稍后再试。', false);
    }
}

// 初始化聊天功能
function initChat() {
    // 发送按钮点击事件
    sendBtn.addEventListener('click', handleSendMessage);
    
    // 回车键发送消息
    chatInput.addEventListener('keypress', (e) => {
        if (e.key === 'Enter') {
            handleSendMessage();
        }
    });
    
    // 清空聊天记录
    clearChat.addEventListener('click', () => {
        chatMessages.innerHTML = '<div class="message bot-message"><div class="message-content"><p>您好！我是您的智能旅行助手。有什么可以帮助您的吗？</p></div></div>';
    });
    
    // 搜索框功能
    searchBtn.addEventListener('click', () => {
        const query = searchInput.value.trim();
        if (query) {
            chatInput.value = query;
            handleSendMessage();
            // 滚动到聊天区域
            document.querySelector('.chat-section').scrollIntoView({ behavior: 'smooth' });
        }
    });
    
    // 搜索框回车键
    searchInput.addEventListener('keypress', (e) => {
        if (e.key === 'Enter') {
            searchBtn.click();
        }
    });
}

// 导航栏交互
function initNavigation() {
    const navLinks = document.querySelectorAll('.nav-link');
    
    navLinks.forEach(link => {
        link.addEventListener('click', (e) => {
            // 移除所有活动状态
            navLinks.forEach(l => l.classList.remove('active'));
            
            // 添加当前活动状态
            link.classList.add('active');
            
            // 平滑滚动到目标区域
            const targetId = link.getAttribute('href');
            const targetElement = document.querySelector(targetId);
            if (targetElement) {
                e.preventDefault();
                targetElement.scrollIntoView({ behavior: 'smooth' });
            }
        });
    });
}

// 滚动监听 - 导航栏活动状态
function initScrollSpy() {
    const sections = document.querySelectorAll('section[id]');
    const navLinks = document.querySelectorAll('.nav-link');
    
    window.addEventListener('scroll', () => {
        let current = '';
        
        sections.forEach(section => {
            const sectionTop = section.offsetTop - 100;
            const sectionHeight = section.clientHeight;
            if (pageYOffset >= sectionTop) {
                current = section.getAttribute('id');
            }
        });
        
        navLinks.forEach(link => {
            link.classList.remove('active');
            if (link.getAttribute('href') === `#${current}`) {
                link.classList.add('active');
            }
        });
    });
}

// 初始化页面动画
function initAnimations() {
    // 滚动动画
    const observerOptions = {
        threshold: 0.1,
        rootMargin: '0px 0px -50px 0px'
    };
    
    const observer = new IntersectionObserver((entries) => {
        entries.forEach(entry => {
            if (entry.isIntersecting) {
                entry.target.style.opacity = '1';
                entry.target.style.transform = 'translateY(0)';
            }
        });
    }, observerOptions);
    
    // 为卡片元素添加动画
    const cards = document.querySelectorAll('.feature-card, .destination-card');
    cards.forEach(card => {
        card.style.opacity = '0';
        card.style.transform = 'translateY(30px)';
        card.style.transition = 'opacity 0.6s ease, transform 0.6s ease';
        observer.observe(card);
    });
}

// 页面加载完成后初始化
document.addEventListener('DOMContentLoaded', () => {
    initThemeToggle();
    initChat();
    initNavigation();
    initScrollSpy();
    initAnimations();
    
    console.log('EasyTravel 前端页面已加载完成！');
});

// 添加一些全局工具函数
window.EasyTravel = {
    // 格式化日期
    formatDate(date) {
        return new Date(date).toLocaleString('zh-CN', {
            year: 'numeric',
            month: '2-digit',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit'
        });
    },
    
    // 显示通知
    showNotification(message, type = 'info') {
        // 创建通知元素
        const notification = document.createElement('div');
        notification.className = `notification notification-${type}`;
        notification.innerHTML = `<p>${message}</p>`;
        
        // 添加到页面
        document.body.appendChild(notification);
        
        // 显示动画
        setTimeout(() => {
            notification.classList.add('show');
        }, 100);
        
        // 自动隐藏
        setTimeout(() => {
            notification.classList.remove('show');
            setTimeout(() => {
                document.body.removeChild(notification);
            }, 300);
        }, 3000);
    },
    
    // 复制到剪贴板
    async copyToClipboard(text) {
        try {
            await navigator.clipboard.writeText(text);
            this.showNotification('已复制到剪贴板', 'success');
        } catch (error) {
            console.error('复制失败:', error);
            this.showNotification('复制失败', 'error');
        }
    }
};

// 添加通知样式
const style = document.createElement('style');
style.textContent = `
    .notification {
        position: fixed;
        top: 20px;
        right: 20px;
        padding: 12px 20px;
        border-radius: 8px;
        color: white;
        font-size: 14px;
        font-weight: 500;
        opacity: 0;
        transform: translateX(100%);
        transition: all 0.3s ease;
        z-index: 9999;
        box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
    }
    
    .notification.show {
        opacity: 1;
        transform: translateX(0);
    }
    
    .notification-info {
        background-color: #0071e3;
    }
    
    .notification-success {
        background-color: #34c759;
    }
    
    .notification-error {
        background-color: #ff3b30;
    }
    
    .notification-warning {
        background-color: #ff9500;
    }
`;
document.head.appendChild(style);