import React, { useState, useEffect, useRef } from 'react';

// ====== 类型定义 ======
interface Message {
  id: string;
  role: 'user' | 'assistant';
  content: string;
}

type ControllerType = 'chat' | 'rag' | 'agent' | 'mcp' | 'tool';

interface ItineraryDay {
  day: string;
  city: string;
  highlights: string[];
  transport: string;
  description: string;
}

interface Itinerary {
  title: string;
  days: ItineraryDay[];
}

interface EventSourceLike {
  url: string;
  readyState: number;
  onmessage?: (event: { data: string }) => void;
  onerror?: (error: any) => void;
  close: () => void;
}

interface EventSourceOptions {
  headers?: Record<string, string>;
  withCredentials?: boolean;
  body?: string;
}

// ====== SSE Polyfill（不使用 Promise / startsWith / includes）======

const READY_STATE_CONNECTING = 0;
const READY_STATE_OPEN = 1;
const READY_STATE_CLOSED = 2;

function createEventSource(url: string, options: EventSourceOptions = {}): EventSourceLike {
  const eventSource: EventSourceLike = {
    url,
    readyState: READY_STATE_CONNECTING,
    onmessage: undefined,
    onerror: undefined,
    close: () => {}
  };

  let xhr: XMLHttpRequest | null = null;

  const connect = () => {
    xhr = new XMLHttpRequest();
    xhr.open('POST', url, true);

    // 设置请求头
    if (options.headers) {
      for (const key in options.headers) {
        if (Object.prototype.hasOwnProperty.call(options.headers, key)) {
          xhr.setRequestHeader(key, options.headers[key]);
        }
      }
    }

    xhr.setRequestHeader('Accept', 'text/event-stream');
    xhr.setRequestHeader('Cache-Control', 'no-cache');
    xhr.setRequestHeader('X-Requested-With', 'XMLHttpRequest');

    // 处理响应
    let lastPosition = 0;
    let buffer = '';

    xhr.onreadystatechange = function () {
      if (!xhr) return;

      if (xhr.readyState === 3 || xhr.readyState === 4) {
        if (eventSource.readyState === READY_STATE_CONNECTING) {
          eventSource.readyState = READY_STATE_OPEN;
        }

        const text = xhr.responseText || '';
        if (text.length > lastPosition) {
          const chunk = text.substring(lastPosition);
          lastPosition = text.length;
          buffer += chunk;

          // 把 \r\n 统一成 \n，按空行拆事件
          buffer = buffer.replace(/\r\n/g, '\n');
          let index = buffer.indexOf('\n\n');
          while (index !== -1) {
            const eventText = buffer.substring(0, index);
            buffer = buffer.substring(index + 2);
            handleEventText(eventText, eventSource);
            index = buffer.indexOf('\n\n');
          }
        }

        if (xhr.readyState === 4) {
          eventSource.readyState = READY_STATE_CLOSED;

          // 最后兜底处理剩余 buffer
          if (buffer.replace(/\s/g, '').length > 0) {
            handleEventText(buffer, eventSource);
            buffer = '';
          }

          if (xhr.status !== 200 && eventSource.onerror) {
            eventSource.onerror(new Error('HTTP ' + xhr.status + ': ' + xhr.statusText));
          }
        }
      }
    };

    xhr.onerror = function () {
      if (eventSource.onerror) {
        eventSource.onerror(new Error('Network error'));
      }
    };

    // 不使用 Promise / async，这里同步 send
    // 请求体：如果 URL 自己带 query，就不再带 body
    const requestBody = url.indexOf('?') >= 0 ? '' : options.body || '';
    xhr.send(requestBody);
  };

  function handleEventText(eventText: string, es: EventSourceLike) {
    const normalized = eventText.replace(/\r\n/g, '\n');
    const lines = normalized.split('\n');
    let data = '';

    for (let i = 0; i < lines.length; i++) {
      const line = lines[i];
      // 等价于 line.startsWith('data: ')
      if (line.indexOf('data: ') === 0) {
        const value = line.substring(6); // 去掉 'data: '
        if (data !== '') {
          data += '\n';
        }
        data += value;
      }
    }

    // 如果没有任何 data: 行，但整块有内容，就兜底整个发出去
    if (data === '' && eventText.replace(/\s/g, '').length > 0) {
      data = eventText;
    }

    if (data !== '' && es.onmessage) {
      es.onmessage({ data });
    }
  }

  eventSource.close = () => {
    if (xhr) {
      xhr.abort();
      xhr = null;
    }
    eventSource.readyState = READY_STATE_CLOSED;
  };

  connect();
  return eventSource;
}

// ====== 组件本体 ======

const TravelAgentPage: React.FC = () => {
  const [mousePos, setMousePos] = useState({ x: 0, y: 0 });

  const [messages, setMessages] = useState<Message[]>([
    { id: '1', role: 'assistant', content: '你好！我是你的AI旅游助手，可以帮你规划完美的旅行路线。请告诉我你的出行计划，比如目的地、时间、偏好等。' },
    { id: '2', role: 'user', content: '我想在五一假期去上海和北京玩5天，喜欢历史文化景点，预算适中。' },
    { id: '3', role: 'assistant', content: '好的，我为你规划了一个5天的上海-北京历史文化之旅。请查看右侧的行程安排，如有需要可以随时调整。' }
  ]);

  const [inputValue, setInputValue] = useState('');
  const [selectedController, setSelectedController] = useState<ControllerType>('agent');
  const [currentStatusIndex, setCurrentStatusIndex] = useState(0);
  const [isStreaming, setIsStreaming] = useState(false);

  const statusMessages = [
    '正在理解你的出行偏好…',
    '正在查询高铁车次…',
    '正在组合景点和交通…',
    '正在优化行程时间安排…',
    '正在计算预算分配…'
  ];

  const messagesEndRef = useRef<HTMLDivElement | null>(null);

  // 虚拟行程（右侧假数据）
  const itinerary: Itinerary = {
    title: '上海 → 北京 · 5日历史文化之旅',
    days: [
      {
        day: 'Day 1',
        city: '上海',
        highlights: ['外滩', '南京路', '豫园'],
        transport: '高铁二等座',
        description: '上午抵达上海，游览外滩和南京路步行街，感受老上海的繁华。下午参观豫园，体验传统园林文化。'
      },
      {
        day: 'Day 2',
        city: '上海',
        highlights: ['上海博物馆', '田子坊', '新天地'],
        transport: '地铁+步行',
        description: '全天在上海博物馆深入了解中国古代艺术，下午漫步田子坊和新天地，感受上海的文艺气息。'
      },
      {
        day: 'Day 3',
        city: '上海 → 北京',
        highlights: ['天安门广场', '故宫'],
        transport: '高铁二等座',
        description: '上午乘坐高铁前往北京，下午参观天安门广场和故宫，感受中华文明的博大精深。'
      },
      {
        day: 'Day 4',
        city: '北京',
        highlights: ['天坛', '颐和园'],
        transport: '地铁+公交',
        description: '上午游览天坛公园，了解古代皇家祭祀文化。下午前往颐和园，欣赏皇家园林的美景。'
      },
      {
        day: 'Day 5',
        city: '北京',
        highlights: ['长城', '798艺术区'],
        transport: '公交+地铁',
        description: '上午登长城，体验世界文化遗产的雄伟。下午参观798艺术区，感受现代艺术的魅力。'
      }
    ]
  };

  // 鼠标移动
  const handleMouseMove = (e: React.MouseEvent<HTMLDivElement>) => {
    const { clientX, clientY } = e;
    const { innerWidth, innerHeight } = window;
    const x = clientX / innerWidth - 0.5;
    const y = clientY / innerHeight - 0.5;
    setMousePos({ x, y });
  };

  // 根据控制器选择 API 路径
  const getApiEndpoint = (controller: ControllerType): string => {
    switch (controller) {
      case 'chat':
        return '/travel/chat';           // 如果有 context-path=/api，则改成 '/api/travel/chat'
      case 'rag':
        return '/travel/rag';
      case 'agent':
        return '/travel/agent/dynamic';
      case 'mcp':
        return '/travel/mcp';
      case 'tool':
        return '/travel/tool-call';
      default:
        return '/travel/agent/dynamic';
    }
  };

  // 发送消息（注意：这里不再 async，不需要 Promise）
  const handleSendMessage = () => {
    if (inputValue.replace(/\s/g, '') === '' || isStreaming) return;

    // 添加用户消息
    const userMessage: Message = {
      id: Date.now().toString(),
      role: 'user',
      content: inputValue
    };
    setMessages(prev => [...prev, userMessage]);
    const currentInput = inputValue;
    setInputValue('');
    setIsStreaming(true);

    const endpoint = getApiEndpoint(selectedController);
    const chatId = 'travel-chat-' + Date.now();

    try {
      const url = endpoint + '?prompt=' + encodeURIComponent(currentInput) + '&chatId=' + chatId;

      const es = createEventSource(url, {
        headers: {
          'Content-Type': 'text/plain'
        }
      });

      // 先插入一个空的助手消息，后面不断追加内容
      const assistantId = (Date.now() + 1).toString();
      let assistantContent = '';
      setMessages(prev => [
        ...prev,
        { id: assistantId, role: 'assistant', content: '' }
      ]);

      es.onmessage = (event) => {
        if (!event.data) return;
        assistantContent += event.data;
        setMessages(prev =>
            prev.map(m => (m.id === assistantId ? { ...m, content: assistantContent } : m))
        );
      };

      es.onerror = (error) => {
        console.error('SSE连接错误:', error);
        es.close();
        setIsStreaming(false);

        if (assistantContent === '') {
          setMessages(prev =>
              prev.map(m =>
                  m.id === assistantId
                      ? { ...m, content: '抱歉，处理您的请求时出现错误，请稍后再试。' }
                      : m
              )
          );
        }
      };

      // 把当前 SSE 挂到 window 方便调试 / 清理
      (window as any).currentEventSource = es;
    } catch (e) {
      console.error('发送消息失败:', e);
      setIsStreaming(false);

      const errorMsg: Message = {
        id: (Date.now() + 1).toString(),
        role: 'assistant',
        content: '抱歉，发送消息时出现错误，请稍后再试。'
      };
      setMessages(prev => [...prev, errorMsg]);
    }
  };

  const handleKeyDown = (e: React.KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      handleSendMessage();
    }
  };

  // Agent 状态轮播
  useEffect(() => {
    const timer = setInterval(() => {
      setCurrentStatusIndex(prev => (prev + 1) % statusMessages.length);
    }, 3000);
    return () => clearInterval(timer);
  }, []);

  // 消息滚动到底部
  useEffect(() => {
    if (messagesEndRef.current) {
      messagesEndRef.current.scrollIntoView({ behavior: 'smooth' });
    }
  }, [messages]);

  // 卸载时关闭 SSE
  useEffect(() => {
    return () => {
      const es = (window as any).currentEventSource as EventSourceLike | undefined;
      if (es) {
        es.close();
      }
    };
  }, []);

  // ===== JSX 渲染 =====
  return (
      <div
          className="min-h-screen bg-slate-950 text-slate-100 overflow-hidden relative"
          onMouseMove={handleMouseMove}
      >
        {/* 背景光斑 */}
        <div
            className="absolute top-1/4 left-1/4 w-96 h-96 rounded-full bg-gradient-to-br from-cyan-400/20 to-blue-500/20 blur-3xl transition-transform duration-300 ease-out"
            style={{ transform: `translate3d(${mousePos.x * 100}px, ${mousePos.y * 100}px, 0)` }}
        />
        <div
            className="absolute bottom-1/3 right-1/3 w-80 h-80 rounded-full bg-gradient-to-br from-purple-500/20 to-pink-500/20 blur-3xl transition-transform duration-300 ease-out"
            style={{ transform: `translate3d(${mousePos.x * -80}px, ${mousePos.y * -80}px, 0)` }}
        />

        {/* 顶部导航 */}
        <nav className="fixed top-0 left-0 right-0 z-50 backdrop-blur-md bg-slate-950/60 border-b border-white/10">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
            <div className="flex items-center justify-between h-16">
              <div className="flex items-center space-x-2">
                <div className="w-6 h-6 rounded-md bg-gradient-to-br from-cyan-400 to-blue-500" />
                <span className="font-bold text-lg">EasyTravel</span>
              </div>
              <div className="hidden md:flex items-center space-x-8">
                <a href="#" className="text-slate-300 hover:text-white transition-colors">
                  首页
                </a>
                <a href="#" className="text-slate-300 hover:text-white transition-colors">
                  我的行程
                </a>
                <a href="#" className="text-slate-300 hover:text-white transition-colors">
                  帮助
                </a>
              </div>
              <div className="flex items-center space-x-3">
                <div className="w-8 h-8 rounded-full bg-gradient-to-br from-cyan-400 to-blue-500" />
                <span className="hidden sm:inline">Jack Liu</span>
              </div>
            </div>
          </div>
        </nav>

        {/* 主内容 */}
        <main className="pt-20 pb-16 px-4 sm:px-6 lg:px-8">
          <div className="max-w-7xl mx-auto">
            <div
                className="rounded-3xl border border-white/10 bg-white/5 backdrop-blur-xl shadow-xl overflow-hidden transition-transform duration-150 ease-out"
                style={{ transform: `translate3d(${mousePos.x * 15}px, ${mousePos.y * 15}px, 0)` }}
            >
              {/* 状态条 */}
              <div className="px-6 py-3 bg-slate-900/50 border-b border-white/5 flex items-center">
                <div className="w-2 h-2 rounded-full bg-cyan-400 mr-3 animate-pulse" />
                <span className="text-sm text-slate-300">
                {statusMessages[currentStatusIndex]}
              </span>
              </div>

              {/* 控制器选择 */}
              <div className="px-6 py-3 bg-slate-900/30 border-b border-white/5 flex items-center flex-wrap gap-2">
                <span className="text-sm text-slate-400 mr-2">控制器:</span>
                <div className="flex flex-wrap gap-2">
                  {(['agent', 'chat', 'rag', 'mcp', 'tool'] as ControllerType[]).map(ctrl => (
                      <button
                          key={ctrl}
                          onClick={() => setSelectedController(ctrl)}
                          className={
                              'px-3 py-1 rounded-full text-xs font-medium transition-colors ' +
                              (selectedController === ctrl
                                  ? 'bg-cyan-500 text-white'
                                  : 'bg-slate-800 text-slate-300 hover:bg-slate-700')
                          }
                      >
                        {ctrl === 'agent'
                            ? 'Dynamic Agent'
                            : ctrl === 'chat'
                                ? 'Chat Stream'
                                : ctrl === 'rag'
                                    ? 'RAG'
                                    : ctrl === 'mcp'
                                        ? 'MCP'
                                        : 'Tool Call'}
                      </button>
                  ))}
                </div>
                <span className="text-xs text-slate-500 ml-2">
                当前:{' '}
                  {selectedController === 'agent'
                      ? 'Dynamic Agent'
                      : selectedController === 'chat'
                          ? 'Chat Stream'
                          : selectedController === 'rag'
                              ? 'RAG'
                              : selectedController === 'mcp'
                                  ? 'MCP'
                                  : 'Tool Call'}
              </span>
              </div>

              {/* 左右布局 */}
              <div className="flex flex-col lg:flex-row min-h-[70vh]">
                {/* 左：对话区 */}
                <div className="flex-1 border-r border-white/10 flex flex-col">
                  <div className="p-6 border-b border-white/10">
                    <h2 className="text-xl font-semibold">对话 · 行程规划</h2>
                  </div>

                  <div className="flex-1 overflow-y-auto p-4 space-y-4">
                    {messages.map(msg => (
                        <div
                            key={msg.id}
                            className={'flex ' + (msg.role === 'user' ? 'justify-end' : 'justify-start')}
                        >
                          <div
                              className={
                                  'max-w-[80%] rounded-2xl px-4 py-3 ' +
                                  (msg.role === 'user'
                                      ? 'bg-gradient-to-br from-cyan-500 to-blue-600 text-white rounded-br-none'
                                      : 'bg-slate-800 text-slate-200 rounded-bl-none')
                              }
                          >
                            <p className="whitespace-pre-wrap">{msg.content}</p>
                          </div>
                        </div>
                    ))}
                    {isStreaming && (
                        <div className="flex justify-start">
                          <div className="max-w-[80%] rounded-2xl px-4 py-3 bg-slate-800 text-slate-200 rounded-bl-none">
                            <div className="flex space-x-1">
                              <div className="w-2 h-2 rounded-full bg-cyan-400 animate-bounce" />
                              <div
                                  className="w-2 h-2 rounded-full bg-cyan-400 animate-bounce"
                                  style={{ animationDelay: '0.2s' }}
                              />
                              <div
                                  className="w-2 h-2 rounded-full bg-cyan-400 animate-bounce"
                                  style={{ animationDelay: '0.4s' }}
                              />
                            </div>
                          </div>
                        </div>
                    )}
                    <div ref={messagesEndRef} />
                  </div>

                  {/* 输入区 */}
                  <div className="p-4 border-t border-white/10">
                    <div className="flex space-x-2">
                    <textarea
                        value={inputValue}
                        onChange={e => setInputValue(e.target.value)}
                        onKeyDown={handleKeyDown}
                        placeholder="描述你的旅行需求，例如：我想在五一假期去上海和北京玩5天..."
                        className="flex-1 rounded-2xl bg-slate-900/50 border border-white/10 px-4 py-3 text-slate-200 resize-none focus:outline-none focus:ring-2 focus:ring-cyan-500/50"
                        rows={2}
                    />
                      <button
                          onClick={handleSendMessage}
                          disabled={inputValue.replace(/\s/g, '') === '' || isStreaming}
                          className="self-end h-12 w-12 rounded-full bg-gradient-to-br from-cyan-500 to-blue-600 flex items-center justify-center hover:from-cyan-400 hover:to-blue-500 disabled:opacity-50 disabled:cursor-not-allowed transition-all"
                      >
                        {isStreaming ? (
                            <div className="w-5 h-5 border-2 border-white border-t-transparent rounded-full animate-spin" />
                        ) : (
                            <svg
                                xmlns="http://www.w3.org/2000/svg"
                                className="h-5 w-5 text-white"
                                viewBox="0 0 20 20"
                                fill="currentColor"
                            >
                              <path d="M10.894 2.553a1 1 0 00-1.788 0l-7 14a1 1 0 001.169 1.409l5-1.429A1 1 0 009 15.571V11a1 1 0 112 0v4.571a1 1 0 00.725.962l5 1.428a1 1 0 001.17-1.408l-7-14z" />
                            </svg>
                        )}
                      </button>
                    </div>
                    <p className="text-xs text-slate-500 mt-2 text-center">
                      Enter发送，Shift+Enter换行
                    </p>
                  </div>
                </div>

                {/* 右：行程区 */}
                <div className="flex-1 flex flex-col">
                  <div className="p-6 border-b border-white/10">
                    <h2 className="text-xl font-semibold">{itinerary.title}</h2>
                  </div>
                  <div className="flex-1 overflow-y-auto p-4 space-y-4">
                    {itinerary.days.map((day, idx) => (
                        <div
                            key={idx}
                            className="rounded-2xl bg-slate-900/50 border border-white/10 p-5 hover:border-cyan-500/30 transition-colors"
                        >
                          <div className="flex justify-between items-start">
                            <div>
                          <span className="inline-block px-3 py-1 rounded-full bg-cyan-500/10 text-cyan-400 text-sm font-medium mb-2">
                            {day.day}
                          </span>
                              <h3 className="text-lg font-semibold text-slate-100">{day.city}</h3>
                            </div>
                            <span className="text-sm text-slate-400">交通：{day.transport}</span>
                          </div>
                          <div className="flex flex-wrap gap-2 my-3">
                            {day.highlights.map((h, i) => (
                                <span
                                    key={i}
                                    className="px-3 py-1 rounded-full bg-slate-800 text-slate-300 text-sm"
                                >
                            {h}
                          </span>
                            ))}
                          </div>
                          <p className="text-slate-400">{day.description}</p>
                        </div>
                    ))}
                  </div>
                  <div className="p-4 border-t border-white/10 flex space-x-3">
                    <button className="flex-1 py-3 px-4 rounded-2xl bg-slate-800 hover:bg-slate-700 text-slate-200 transition-colors flex items-center justify-center">
                      <svg
                          xmlns="http://www.w3.org/2000/svg"
                          className="h-5 w-5 mr-2"
                          viewBox="0 0 20 20"
                          fill="currentColor"
                      >
                        <path
                            fillRule="evenodd"
                            d="M3 17a1 1 0 011-1h12a1 1 0 110 2H4a1 1 0 01-1-1zm3.293-7.707a1 1 0 011.414 0L9 10.586V3a1 1 0 112 0v7.586l1.293-1.293a1 1 0 111.414 1.414l-3 3a1 1 0 01-1.414 0l-3-3a1 1 0 010-1.414z"
                            clipRule="evenodd"
                        />
                      </svg>
                      下载行程（预留）
                    </button>
                    <button className="flex-1 py-3 px-4 rounded-2xl bg-gradient-to-br from-cyan-600 to-blue-700 hover:from-cyan-500 hover:to-blue-600 text-white transition-all flex items-center justify-center">
                      <svg
                          xmlns="http://www.w3.org/2000/svg"
                          className="h-5 w-5 mr-2"
                          viewBox="0 0 20 20"
                          fill="currentColor"
                      >
                        <path
                            fillRule="evenodd"
                            d="M4 2a1 1 0 011 1v2.101a7.002 7.002 0 0111.601 2.566 1 1 0 11-1.885.666A5.002 5.002 0 005.999 7H9a1 1 0 010 2H4a1 1 0 01-1-1V3a1 1 0 011-1zm.008 9.057a1 1 0 011.276.61A5.002 5.002 0 0014.001 13H11a1 1 0 110-2h5a1 1 0 011 1v5a1 1 0 11-2 0v-2.101a7.002 7.002 0 01-11.601-2.566 1 1 0 01.61-1.276z"
                            clipRule="evenodd"
                        />
                      </svg>
                      重新生成（预留）
                    </button>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </main>

        <footer className="py-6 text-center text-slate-500 text-sm">
          <p>© 2025 EasyTravel · AI 旅游规划助手</p>
          <p className="mt-1 text-xs">当前页面仅为前端示例，真实行程由后端 Agent 动态生成</p>
        </footer>
      </div>
  );
};

export default TravelAgentPage;