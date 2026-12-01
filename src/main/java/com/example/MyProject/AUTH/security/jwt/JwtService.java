package com.example.MyProject.AUTH.security.jwt;

import com.example.MyProject.AUTH.entity.Account;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

@Service
public class JwtService {
    @Value("${jwt.secret}")
    private String secret;
    @Value("${jwt.expiration}")
    private Long expiration;

    //Create Token
    public String generateToken(Account account) {

        Map<String, Object> claims = new HashMap<>();
        claims.put("role", account.getRole());
        claims.put("id", account.getId());
        claims.put("accountname", account.getAccountname());
        claims.put("enabled", account.isEnabled());
        return createToken(claims, account.getGmail());
    }

    private String createToken(Map<String, Object> claims, String subject) {
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .setIssuedAt(new Date(System.currentTimeMillis()))
                .setExpiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    private Key getSigningKey() {
        byte[] keyBytes = Base64.getDecoder().decode(secret);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    // Get gmail to token
    public String extractUsername(String token) {
        return extractClaims(token, Claims::getSubject);
    }

    public Long getIdfromJWT(String token) {
        Claims claims= extractAllClaims(token);
        return claims.get("id",Long.class);
    }

    public <T> T extractClaims(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    // Check token expire & cross-verify Account ID claim against DB Account
    public Boolean validateToken(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        if (username == null || !username.equalsIgnoreCase(userDetails.getUsername()) || isTokenExpired(token)) {
            return false;
        }
        if (userDetails instanceof Account account && account.getId() != null) {
            Long tokenAccountId = getIdfromJWT(token);
            return Objects.equals(tokenAccountId, account.getId());
        }
        return true;
    }

    private Boolean isTokenExpired(String token) {
        Date expiration = extractClaims(token, Claims::getExpiration);
        return expiration.before(new Date());
    }
}
