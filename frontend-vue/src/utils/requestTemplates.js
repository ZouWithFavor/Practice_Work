export const SAMPLE_REQUEST = {
  event_id: "演示事件一号",
  model_language: "en",
  source_post: {
    id_str: "10001",
    text: "突发消息：一条未经证实的说法正在社交媒体上迅速传播",
    created_at: "2015-01-07 12:13:01",
    user: {
      screen_name: "来源账号",
      name: "来源账号",
      description: "新闻观察者",
      followers_count: 1200,
      friends_count: 300,
      statuses_count: 4500,
      verified: false,
      geo_enabled: false,
      created_at: "2009-07-26 12:40:25"
    }
  },
  propagation_posts: [
    {
      id_str: "10002",
      text: "这是真的吗？我看到到处都在传",
      created_at: "2015-01-07 12:20:01",
      in_reply_to_status_id_str: "10001",
      user: {
        screen_name: "用户甲账号",
        name: "用户甲",
        description: "观察者",
        followers_count: 80,
        friends_count: 120,
        statuses_count: 800,
        verified: false,
        geo_enabled: false,
        created_at: "2014-07-07 02:26:03"
      }
    },
    {
      id_str: "10003",
      text: "请先核实消息，再决定是否转发",
      created_at: "2015-01-07 12:32:01",
      in_reply_to_status_id_str: "10002",
      user: {
        screen_name: "用户乙账号",
        name: "用户乙",
        description: "事实核查者",
        followers_count: 300,
        friends_count: 180,
        statuses_count: 2600,
        verified: false,
        geo_enabled: true,
        created_at: "2009-04-16 19:42:07"
      }
    }
  ],
  top_k: 5
};

export function createEmptyUser() {
  return {
    screen_name: "",
    name: "",
    description: "",
    followers_count: 0,
    friends_count: 0,
    statuses_count: 0,
    verified: false,
    geo_enabled: false,
    created_at: ""
  };
}

export function createEmptySourcePost() {
  return {
    id_str: "",
    text: "",
    created_at: "",
    user: createEmptyUser()
  };
}

export function createEmptyPropagationPost() {
  return {
    id_str: "",
    text: "",
    created_at: "",
    in_reply_to_status_id_str: "",
    user: createEmptyUser()
  };
}

export function clonePayload(payload) {
  return JSON.parse(JSON.stringify(payload));
}
