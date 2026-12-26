import logger from '../shared/utils/logger.js';

export { logger };

const AUTH_WATCH_PREFIXES = ['/auth/', '/recovery/', '/otp/', '/setup-admin'];
const SENSITIVE_ACTION_PATTERNS = [
  '/clear',
  '/pay',
  '/confirm-payment',
  '/delete-account',
  '/patients/me',
  '/setup-admin',
  '/recovery/',
];

export function requestLogger(req, res, next) {
  const start = Date.now();
  
  res.on('finish', () => {
    const duration = Date.now() - start;
    const url = req.originalUrl || '';
    const isMutation = ['POST', 'PUT', 'PATCH', 'DELETE'].includes(req.method);
    
    if (duration > 2000) {
      logger.warn('slow_request', {
        method: req.method,
        url,
        duration,
        ip: req.ip
      });
    }
    
    if (res.statusCode >= 500) {
      logger.error('server_error', {
        method: req.method,
        url,
        status: res.statusCode,
        ip: req.ip
      });
    } else if (res.statusCode >= 400 && AUTH_WATCH_PREFIXES.some((p) => url.includes(p))) {
      logger.warn('auth_failure', {
        method: req.method,
        url,
        status: res.statusCode,
        userId: req.user?.id || null,
        userType: req.user?.type || req.user?.role || null,
        ip: req.ip
      });
    } else if (isMutation && res.statusCode < 400 && SENSITIVE_ACTION_PATTERNS.some((p) => url.includes(p))) {
      logger.info('sensitive_action', {
        method: req.method,
        url,
        status: res.statusCode,
        userId: req.user?.id || null,
        userType: req.user?.type || req.user?.role || null,
        ip: req.ip
      });
    }
  });
  
  next();
}
