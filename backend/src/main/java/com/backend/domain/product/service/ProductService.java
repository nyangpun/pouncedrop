package com.backend.domain.product.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.product.dto.ProductCreateRequest;
import com.backend.domain.product.dto.ProductResponse;
import com.backend.domain.product.dto.ProductUpdateRequest;
import com.backend.domain.product.entity.Product;
import com.backend.domain.product.entity.Stock;
import com.backend.domain.product.repository.ProductRepository;
import com.backend.domain.product.repository.StockRepository;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;
import com.backend.global.response.PageResponse;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductService {

	private final ProductRepository productRepository;
	private final StockRepository stockRepository;
	private final ApplicationEventPublisher eventPublisher;

	public PageResponse<ProductResponse> search(String keyword, int page, int size) {
		return PageResponse.from(productRepository.search(keyword, PageRequest.of(page, size)));
	}

	public ProductResponse get(Long productId) {
		return productRepository.findDetail(productId)
			.orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
	}

	@Transactional
	public ProductResponse create(ProductCreateRequest request) {
		Product product = productRepository.save(new Product(request.name(), request.description(),
			request.price(), request.maxPerOrder(), request.maxPerUser(), request.openAt()));
		return toResponse(stockRepository.save(new Stock(product, request.totalQuantity())));
	}

	@Transactional
	public ProductResponse update(Long productId, ProductUpdateRequest request) {
		Stock stock = findStock(productId);
		stock.getProduct().update(request.name(), request.description(),
			request.price(), request.maxPerOrder(), request.maxPerUser(), request.openAt());
		eventPublisher.publishEvent(new ProductOpenTimeChanged(productId, request.openAt()));
		return toResponse(stock);
	}

	@Transactional
	public ProductResponse changeStock(Long productId, int totalQuantity) {
		Stock stock = findStock(productId);
		stock.changeTotal(totalQuantity);
		return toResponse(stock);
	}

	@Transactional
	public void delete(Long productId) {
		Stock stock = findStock(productId);
		Product product = stock.getProduct();
		try {
			stockRepository.delete(stock);
			productRepository.delete(product);
			productRepository.flush();
		} catch (DataIntegrityViolationException e) {
			// 주문이 상품을 외래 키로 가리키고 있다
			throw new BusinessException(ErrorCode.PRODUCT_HAS_ORDERS);
		}
	}

	private Stock findStock(Long productId) {
		return stockRepository.findByProductId(productId)
			.orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
	}

	private ProductResponse toResponse(Stock stock) {
		Product product = stock.getProduct();
		return new ProductResponse(product.getId(), product.getName(), product.getDescription(), product.getPrice(),
			product.getMaxPerOrder(), product.getMaxPerUser(), product.getOpenAt(),
			stock.getTotalQuantity(), stock.getQuantity());
	}
}
