// 로그인, 가입 API (서버 : server/routes/auth.js)
import { request } from '#src/api/client.js';
import { ROLES } from '#src/utils/roles.js';

export async function checkUserIdAvailability(userId) {
  const query = new URLSearchParams({ userId });
  const result = await request(`/auth/userIdAvailability?${query}`, { expectedStatus: 200 });
  if (typeof result?.available !== 'boolean') {
    throw new Error('아이디 중복 확인 응답을 읽을 수 없습니다.');
  }
  return result.available;
}

/**
 * 회원가입
 * @param {string} userId
 * @param {string} password
 * @returns {Promise<void>}  회원가입 성공 시 반환 (실패하면 에러)
 */
export async function signup(userId, password) {
  await request('/auth/signup', {
    method: 'POST',
    body: { userId, password },
    expectedStatus: 201,
  });
}

/**
 * 로그인 : 성공하면 토큰
 * @returns {Promise<string>}  로그인 성공 시 발급된 인증 토큰 (JWT)
 */
export async function login(userId, password) {
  const result = await request('/auth/login', {
    method: 'POST',
    body: { userId, password },
    expectedStatus: 200,
  });

  const token = result?.token;
  if (typeof token !== 'string' || !token.trim()) {
    throw new Error('로그인 응답에서 토큰을 받지 못했습니다.');
  }

  return token;
}

/**
 * 토큰의 주인 : 성공하면 { userId, role, credits }
 * @param {string} token  인증 토큰 (로그인 시 발급된 세션 토큰)
 * @returns {Promise<{ userId: string, role: string, credits: number }>}  토큰이 유효하면 주인 정보 반환 (실패하면 에러)
 */
export async function getMe(token) {
  const result = await request('/auth/me', {
    token,
    expectedStatus: 200,
  });

  const user = result?.user;
  if (typeof user?.userId !== 'string' || !user.userId.trim() || !ROLES.includes(user.role)) {
    throw new Error('회원 정보 응답을 읽을 수 없습니다.');
  }

  return user;
}

export async function changePassword(token, currentPassword, newPassword) {
  await request('/auth/me/password', {
    method: 'PATCH',
    token,
    body: { currentPassword, newPassword },
    expectedStatus: 204,
  });
}

export async function logout(token) {
  await request('/auth/logout', {
    method: 'POST',
    token,
    expectedStatus: 204,
  });
}

export async function withdrawAccount(token) {
  await request('/auth/me', {
    method: 'DELETE',
    token,
    expectedStatus: 204,
  });
}
